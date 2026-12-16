package com.github.n_ry.backend.world_override.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.service.WorldBackupService;
import com.github.n_ry.backend.minecraft_server.service.WorldLocator;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.model.NotificationType.Target;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.notification.service.TargetHandledEvent;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_change.service.WorldChangeService;
import com.github.n_ry.backend.world_change.service.WorldSnapshot;
import com.github.n_ry.backend.world_override.dto.CreateOverrideRequest;
import com.github.n_ry.backend.world_override.dto.OverrideOverview;
import com.github.n_ry.backend.world_override.dto.WorldOverrideResponse;
import com.github.n_ry.backend.world_override.dto.WorldVersion;
import com.github.n_ry.backend.world_override.model.WorldOverride;
import com.github.n_ry.backend.world_override.model.WorldOverride.Status;
import com.github.n_ry.backend.world_override.repository.WorldOverrideRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.util.unit.DataSize;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/** ワールド全体の上書き。提案 → 検査 → 管理者の承認 → 管理者の実行（必ずバックアップを取る） */
@Service
public class WorldOverrideService {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldOverrideService.class);

    /** 送信を終えて、まだ結論が出ていないもの。1 人 1 件まで */
    private static final Set<Status> IN_REVIEW = EnumSet.of(Status.CHECKING, Status.SUBMITTED, Status.APPROVED);

    private final WorldOverrideRepository repository;
    private final OverrideStorage storage;
    private final WorldBackupService backups;
    private final WorldChangeService changes;
    private final WorldTaskRunner runner;
    private final WorldLocator worldLocator;
    private final RoleChecker roles;
    private final TransactionOperations transaction;
    private final ApplicationEventPublisher events;
    private final long maxSize;

    public WorldOverrideService(
            WorldOverrideRepository repository,
            OverrideStorage storage,
            WorldBackupService backups,
            WorldChangeService changes,
            WorldTaskRunner runner,
            WorldLocator worldLocator,
            RoleChecker roles,
            TransactionOperations transaction,
            ApplicationEventPublisher events,
            @Value("${minecraft.override.max-size}") DataSize maxSize
    ) {
        this.repository = repository;
        this.storage = storage;
        this.backups = backups;
        this.changes = changes;
        this.runner = runner;
        this.worldLocator = worldLocator;
        this.roles = roles;
        this.transaction = transaction;
        this.events = events;
        this.maxSize = maxSize.toBytes();
    }

    /** 検査の途中でバックエンドが落ちた提案を、出し直せる状態に戻す */
    @EventListener(ApplicationReadyEvent.class)
    void resetInterruptedChecks() {
        for (WorldOverride override : repository.findByStatusIn(List.of(Status.CHECKING))) {
            override.setStatus(Status.UPLOADING);
            override.setError(WorldErrorCode.FAILED, "検査の途中でバックエンドが停止しました");
            repository.save(override);
            notifyCheckFailed(override);
        }
    }

    public OverrideOverview getOverview(SecurityUser user) throws IOException {
        boolean admin = roles.hasRole(user, "ADMIN");
        List<WorldOverride> overrides = repository.findAllByOrderByIdDesc();

        List<WorldOverrideResponse> responses = overrides.stream().map(override -> {
            boolean mine = admin || override.isAuthor(user.getUser());
            Status status = override.getStatus();
            boolean waiting = status == Status.SUBMITTED || status == Status.APPROVED;

            return WorldOverrideResponse.from(override, new WorldOverrideResponse.Abilities(
                    mine && waiting,
                    admin && status == Status.SUBMITTED,
                    mine && (waiting || status == Status.UPLOADING),
                    admin && status == Status.APPROVED
            ));
        }).toList();

        Path world = worldLocator.worldDir();
        boolean hasActive = overrides.stream().anyMatch(override -> IN_REVIEW.contains(override.getStatus()));
        return new OverrideOverview(
                responses,
                overrides.stream().noneMatch(override -> isProposedBy(override, user)),
                maxSize,
                world.getFileName().toString(),
                findServerVersion(),
                hasActive ? lastTerrainChange(world) : null,
                changes.findActive().stream().map(change -> new OverrideOverview.Reservation(
                        change.getId(), change.getTitle(), change.getAuthor().getDisplayName())).toList(),
                runner.getLastResult()
        );
    }

    // ===== 提案する人 =====

    /** 送信や検査で止まっている自分の提案があれば、新しいものに置き換える */
    public synchronized Long create(CreateOverrideRequest request, SecurityUser user) throws IOException {
        String title = request.title() == null ? "" : request.title().trim();
        if (title.isEmpty() || title.length() > 100 || request.size() <= 0) {
            throw new WorldTaskException(WorldErrorCode.BROKEN_WORLD, "件名とファイルを確認してください");
        }
        if (request.size() > maxSize) {
            throw new WorldTaskException(WorldErrorCode.TOO_LARGE, "ファイルが大きすぎます");
        }
        if (repository.findByStatusIn(IN_REVIEW).stream().anyMatch(override -> isProposedBy(override, user))) {
            throw new WorldTaskException(WorldErrorCode.ALREADY_PROPOSED, "提案は 1 人 1 件までです");
        }

        for (WorldOverride unfinished : repository.findByStatusIn(List.of(Status.UPLOADING))) {
            if (!unfinished.isAuthor(user.getUser())) continue;
            repository.delete(unfinished);
            storage.delete(unfinished.getId());
        }
        storage.requireSpace(request.size());
        return repository.save(new WorldOverride(title, request.comment(), request.size(), user.getUser())).getId();
    }

    public void upload(long id, long offset, InputStream in, SecurityUser user) throws IOException {
        WorldOverride override = requireUploading(id, user);
        Path part = storage.receive(id, override.getSize() - offset, in);

        try {
            synchronized (this) {
                requireUploading(id, user); // 受け取っている間に検査が始まっていたら、書き込まない
                storage.append(id, offset, part);
            }
        } finally {
            Files.deleteIfExists(part);
        }
    }

    /** 送り終えた ZIP を検査し、問題がなければ承認待ちにする */
    public void submit(long id, SecurityUser user) throws IOException {
        long size = requireUploading(id, user).getSize();

        try {
            storage.requireComplete(id, size);
            runner.start(WorldOperation.OVERRIDE_CHECK, () -> check(id, user));
        } catch (WorldTaskException e) {
            recordSubmitError(id, e);
            throw e;
        }
    }

    private void check(long id, SecurityUser user) throws IOException {
        WorldOverride override = lockForCheck(id, user);

        try {
            storage.requireComplete(id, override.getSize());
            inspect(override);
            override.setStatus(Status.SUBMITTED);
            override.setSubmittedAt(Instant.now());
        } catch (Throwable e) {
            override.setStatus(Status.UPLOADING);
            setError(override, e);
            throw e;
        } finally {
            repository.save(override);
            if (override.getStatus() == Status.SUBMITTED) {
                notifyReviewers(override);
            } else {
                notifyCheckFailed(override);
            }
        }
    }

    /** 検査を始められなかった理由を残す。同時に送られた別の要求で検査が始まっていたら、触らない */
    private synchronized void recordSubmitError(long id, WorldTaskException error) throws IOException {
        WorldOverride override = find(id);
        if (override.getStatus() != Status.UPLOADING) return;
        setError(override, error);
        repository.save(override);
    }

    /** 想定外のエラーの文言はサーバー内の情報を含みうるため、ログだけに残す */
    private static void setError(WorldOverride override, Throwable error) {
        override.setError(WorldTaskRunner.codeOf(error),
                error instanceof WorldTaskException ? error.getMessage() : null);
    }

    /** 検査した後に中身を差し替えられないよう、書き込みを締め切る */
    private synchronized WorldOverride lockForCheck(long id, SecurityUser user) throws IOException {
        WorldOverride override = requireUploading(id, user);
        override.setStatus(Status.CHECKING);
        override.clearError();
        return repository.save(override);
    }

    private void inspect(WorldOverride override) throws IOException {
        WorldVersion serverVersion = serverVersion();

        ProposedWorld.read(storage.zip(override.getId()), world -> {
            world.verify(serverVersion);
            // 版が違っても受け付け、実行する人に確認してもらう
            override.setVersionName(world.version().name());
            override.setDataVersion(world.version().dataVersion());
            override.setRegionFiles(world.countRegionFiles());
            override.setDatapacks(String.join("\n", world.datapacks()));
            override.setLastPlayedAt(world.lastPlayedAt());
        });
    }

    public Path getZip(long id, SecurityUser user) throws IOException {
        WorldOverride override = find(id);
        requireAuthorOrAdmin(override, user);
        if (!IN_REVIEW.contains(override.getStatus()) || !Files.exists(storage.zip(id))) {
            throw new NoSuchFileException("world.zip");
        }
        return storage.zip(id);
    }

    public void cancel(long id, SecurityUser user) throws IOException {
        requireAuthorOrAdmin(find(id), user);

        runner.runExclusively(() -> {
            WorldOverride override = find(id);
            requireStatus(override, Status.UPLOADING, Status.SUBMITTED, Status.APPROVED);
            repository.delete(override);
            markHandled(override);
            notifyAuthor(NotificationType.OVERRIDE_CANCELLED, override, user.getUser(), null);
            storage.delete(id);
            return null;
        });
    }

    // ===== 承認・実行する人（SecurityConfig で Admin のみに制限） =====

    /** 自分の提案も承認できる。誰が承認したかは記録に残る */
    public void review(long id, boolean approve, String comment, SecurityUser user) throws IOException {
        runner.runExclusively(() -> {
            WorldOverride override = find(id);
            requireStatus(override, Status.SUBMITTED);

            override.setStatus(approve ? Status.APPROVED : Status.REJECTED);
            override.setReviewer(user.getUser());
            override.setReviewComment(comment);
            override.setReviewedAt(Instant.now());
            repository.save(override);

            markHandled(override);
            notifyAuthor(approve ? NotificationType.OVERRIDE_APPROVED : NotificationType.OVERRIDE_REJECTED,
                    override, user.getUser(), comment);
            if (approve) {
                events.publishEvent(NotificationEvent.toRole(
                        NotificationType.OVERRIDE_READY, id, override.getTitle(), user.getUser()));
            } else {
                storage.delete(id);
            }
            return null;
        });
    }

    /**
     * @param worldName            押し間違いを防ぐために入力してもらう、サーバーのワールドの名前
     * @param acceptedDataVersion 版の違いを承知で上書きする場合の、確認したときのサーバーの版。確認していなければ null
     */
    public void startApply(long id, String worldName, Integer acceptedDataVersion, SecurityUser user) throws IOException {
        WorldOverride proposed = find(id);
        requireStatus(proposed, Status.APPROVED);
        if (!worldLocator.worldDir().getFileName().toString().equals(worldName)) throw invalidState();
        if (proposed.getDataVersion() != null) {
            requireAccepted(proposed.getDataVersion(), serverVersion().dataVersion(), acceptedDataVersion);
        }

        runner.start(WorldOperation.OVERRIDE, () -> {
            requireStatus(find(id), Status.APPROVED);
            OverrideReplacement replacement =
                    new OverrideReplacement(id, serverVersion().dataVersion(), acceptedDataVersion, user);

            backups.replaceWorld("ワールド全体を上書きする", WorldBackup.Type.BEFORE_OVERRIDE, replacement);

            changes.deleteFiles(replacement.withdrawn);
            try {
                storage.delete(id);
            } catch (IOException e) {
                LOGGER.warn("上書きに使った ZIP を削除できませんでした: {}", id, e);
            }
            runner.log("ワールド全体を上書きしました。");
        });
    }

    private final class OverrideReplacement implements WorldBackupService.Replacement {
        private final long id;
        private final int serverVersion;
        private final Integer acceptedDataVersion;
        private final SecurityUser user;
        private final List<Long> withdrawn = new ArrayList<>();

        private OverrideReplacement(long id, int serverVersion, Integer acceptedDataVersion, SecurityUser user) {
            this.id = id;
            this.serverVersion = serverVersion;
            this.acceptedDataVersion = acceptedDataVersion;
            this.user = user;
        }

        @Override
        public void extract(Path target) throws IOException {
            ProposedWorld.read(storage.zip(id), world -> {
                requireAccepted(world.version().dataVersion(), serverVersion, acceptedDataVersion);
                world.extract(target);
            });
        }

        @Override
        public void finish(Path target, Path currentWorld) throws IOException {
            ProposedWorld.copyPlayers(currentWorld, target);
        }

        @Override
        public void onReplaced(String backupName) {
            transaction.executeWithoutResult(status -> {
                WorldOverride override = repository.findById(id).orElseThrow();
                override.setStatus(Status.APPLIED);
                override.setAppliedBy(user.getUser());
                override.setAppliedAt(Instant.now());
                override.setBackupName(backupName);
                repository.save(override);
                markHandled(override);
                notifyAuthor(NotificationType.OVERRIDE_APPLIED, override, null, null);

                // ほかの承認済みの提案は、上書きする前のワールドを見て承認されたもの
                for (WorldOverride other : repository.findByStatusIn(List.of(Status.APPROVED))) {
                    if (other.getId().equals(id)) continue;
                    other.setStatus(Status.SUBMITTED);
                    repository.save(other);
                    markHandled(other); // 実行待ちではなくなった
                    notifyAuthor(NotificationType.OVERRIDE_REOPENED, other, null, null);
                    notifyReviewers(other);
                }
                withdrawn.addAll(changes.closeForOverride());
            });
        }
    }

    // ===== 通知 =====

    private void notifyReviewers(WorldOverride override) {
        events.publishEvent(NotificationEvent.toRole(
                NotificationType.OVERRIDE_SUBMITTED, override.getId(), override.getTitle(), override.getAuthor()));
    }

    private void notifyCheckFailed(WorldOverride override) {
        notifyAuthor(NotificationType.OVERRIDE_CHECK_FAILED, override, null, override.getErrorCode());
    }

    private void notifyAuthor(NotificationType type, WorldOverride override, User actor, String detail) {
        events.publishEvent(NotificationEvent.toUser(
                type, override.getAuthor(), override.getId(), override.getTitle(), actor, detail));
    }

    private void markHandled(WorldOverride override) {
        events.publishEvent(new TargetHandledEvent(Target.OVERRIDE, override.getId()));
    }

    // ===== 共通 =====

    private static boolean isProposedBy(WorldOverride override, SecurityUser user) {
        return IN_REVIEW.contains(override.getStatus()) && override.isAuthor(user.getUser());
    }

    private static Instant lastTerrainChange(Path world) throws IOException {
        Path dimensions = world.resolve("dimensions");
        if (!Files.isDirectory(dimensions)) return null;

        try (Stream<Path> walk = Files.walk(dimensions)) {
            long latest = walk.filter(path -> path.toString().endsWith(".mca"))
                    .mapToLong(path -> path.toFile().lastModified())
                    .max().orElse(0);
            return latest == 0 ? null : Instant.ofEpochMilli(latest);
        }
    }

    /** 版が違う場合は、今のサーバーの版を見て確認したものだけを通す */
    private static void requireAccepted(int proposedVersion, int serverVersion, Integer acceptedDataVersion) {
        if (proposedVersion == serverVersion) return;
        if (acceptedDataVersion == null || acceptedDataVersion != serverVersion) {
            throw new WorldTaskException(WorldErrorCode.VERSION_MISMATCH, "サーバーと違う版のワールドです");
        }
    }

    private WorldVersion serverVersion() throws IOException {
        return WorldVersion.of(WorldSnapshot.levelData(requireWorld()));
    }

    /** 読めなくても、一覧は表示できるようにする */
    private WorldVersion findServerVersion() {
        try {
            return serverVersion();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("サーバーのワールドの版を読み取れませんでした", e);
            return null;
        }
    }

    private Path requireWorld() throws IOException {
        Path world = worldLocator.worldDir();
        if (!Files.isRegularFile(world.resolve("level.dat"))) {
            throw new WorldTaskException(WorldErrorCode.WORLD_NOT_FOUND, "ワールドが見つかりません");
        }
        return world;
    }

    private WorldOverride requireUploading(long id, SecurityUser user) throws IOException {
        WorldOverride override = find(id);
        if (!override.isAuthor(user.getUser())) throw denied();
        requireStatus(override, Status.UPLOADING);
        return override;
    }

    private void requireAuthorOrAdmin(WorldOverride override, SecurityUser user) {
        if (!override.isAuthor(user.getUser()) && !roles.hasRole(user, "ADMIN")) throw denied();
    }

    private static void requireStatus(WorldOverride override, Status... allowed) {
        if (!List.of(allowed).contains(override.getStatus())) throw invalidState();
    }

    private WorldOverride find(long id) throws IOException {
        return repository.findById(id).orElseThrow(() -> new NoSuchFileException("override " + id));
    }

    private static WorldTaskException invalidState() {
        return new WorldTaskException(WorldErrorCode.INVALID_STATE, "提案の状態が変わっています");
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("この提案を操作する権限がありません");
    }
}
