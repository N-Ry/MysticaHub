package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.service.WorldLocator;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import com.github.n_ry.backend.notification.model.NotificationType;
import com.github.n_ry.backend.notification.model.NotificationType.Target;
import com.github.n_ry.backend.notification.service.NotificationEvent;
import com.github.n_ry.backend.notification.service.TargetHandledEvent;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.world_change.dto.CreateChangeRequest;
import com.github.n_ry.backend.world_change.dto.WorldChangeResponse;
import com.github.n_ry.backend.world_change.model.ChunkArea;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.model.WorldChange.Status;
import com.github.n_ry.backend.world_change.repository.WorldChangeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/** 範囲の予約 → 手元で作業 → 申請 → 承認 → 反映 → （必要なら）取り消し */
@Service
public class WorldChangeService {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldChangeService.class);

    /** 一辺の上限（1024 ブロック） */
    private static final int MAX_CHUNKS = 64;
    private static final int WORLD_LIMIT = 30_000_000;
    private static final Set<Status> ACTIVE =
            EnumSet.of(Status.RESERVED, Status.CHECKING, Status.SUBMITTED, Status.APPROVED);

    private final WorldChangeRepository repository;
    private final ChangeStorage storage;
    private final ChangeInspector inspector;
    private final ChangePreview preview;
    private final ChunkReplacer replacer;
    private final WorldTaskRunner runner;
    private final WorldLocator worldLocator;
    private final RoleChecker roles;
    private final ApplicationEventPublisher events;

    public WorldChangeService(
            WorldChangeRepository repository,
            ChangeStorage storage,
            ChangeInspector inspector,
            ChangePreview preview,
            ChunkReplacer replacer,
            WorldTaskRunner runner,
            WorldLocator worldLocator,
            RoleChecker roles,
            ApplicationEventPublisher events
    ) {
        this.repository = repository;
        this.storage = storage;
        this.inspector = inspector;
        this.preview = preview;
        this.replacer = replacer;
        this.runner = runner;
        this.worldLocator = worldLocator;
        this.roles = roles;
        this.events = events;
    }

    /** 確認の途中でバックエンドが落ちた申請を、出し直せる状態に戻す */
    @EventListener(ApplicationReadyEvent.class)
    void resetInterruptedChecks() {
        for (WorldChange change : repository.findByStatusIn(List.of(Status.CHECKING))) {
            change.setStatus(Status.RESERVED);
            repository.save(change);
            notifyAuthor(NotificationType.CHANGE_CHECK_FAILED, change, null, WorldErrorCode.FAILED.name());
        }
    }

    public List<WorldChangeResponse> list(SecurityUser user) {
        boolean moderator = roles.hasRole(user, "MODERATOR");
        boolean admin = roles.hasRole(user, "ADMIN");

        return repository.findAllByOrderByIdDesc().stream().map(change -> {
            boolean author = change.isAuthor(user.getUser());
            Status status = change.getStatus();

            return WorldChangeResponse.from(change, storage.images(change.getId()), preview.exists(change.getId()), new WorldChangeResponse.Abilities(
                    author && status == Status.RESERVED,
                    change.getSnapshotAt() != null && ACTIVE.contains(status) && (author || moderator),
                    moderator && !author && status == Status.SUBMITTED,
                    moderator && (status == Status.SUBMITTED || status == Status.APPROVED),
                    ACTIVE.contains(status) && status != Status.CHECKING && (author || admin),
                    admin && status == Status.APPROVED,
                    admin && status == Status.MERGED && change.getOverriddenAt() == null
            ));
        }).toList();
    }

    // ===== 申請する人 =====

    public synchronized Long create(CreateChangeRequest request, SecurityUser user) {
        String title = request.title() == null ? "" : request.title().trim();
        boolean outOfWorld = IntStream.of(request.x1(), request.z1(), request.x2(), request.z2())
                .anyMatch(value -> value < -WORLD_LIMIT || value >= WORLD_LIMIT);
        if (title.isEmpty() || title.length() > 100 || request.dimension() == null || outOfWorld) {
            throw new WorldTaskException(WorldErrorCode.INVALID_RANGE, "件名と範囲を確認してください");
        }

        ChunkArea area = ChunkArea.ofBlocks(request.x1(), request.z1(), request.x2(), request.z2());
        if (area.width() > MAX_CHUNKS || area.depth() > MAX_CHUNKS) {
            throw new WorldTaskException(WorldErrorCode.INVALID_RANGE, "範囲が広すぎます");
        }

        WorldChange change = new WorldChange(title, request.dimension(), area, user.getUser());
        for (WorldChange other : repository.findByStatusIn(ACTIVE)) {
            if (change.overlaps(other)) {
                throw new WorldTaskException(WorldErrorCode.OVERLAP, "「" + other.getTitle() + "」の範囲と重なっています");
            }
        }
        return repository.save(change).getId();
    }

    /** 手元用のワールドを書き出す。やり直すと、最新のサーバーの状態が基準になる */
    public void startSnapshot(long id, SecurityUser user) throws IOException {
        requireEditable(id, user);

        runner.start(WorldOperation.SNAPSHOT, () -> {
            WorldChange change = requireEditable(id, user);
            Path target = storage.snapshot(id);
            Path partial = target.resolveSibling("snapshot.part");

            try {
                runner.whileSavingPaused(() -> WorldSnapshot.write(change, requireWorld(), partial));
                // 前の書き出しを元にした内容が混ざらないようにする
                storage.clearUpload(id);
                Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(partial);
            }
            change.setSnapshotAt(Instant.now());
            repository.save(change);
        });
    }

    public Path getSnapshot(long id, SecurityUser user) throws IOException {
        WorldChange change = find(id);
        if (!change.isAuthor(user.getUser()) && !roles.hasRole(user, "MODERATOR")) throw denied();

        Path file = storage.snapshot(id);
        if (!Files.exists(file)) throw new NoSuchFileException("snapshot");
        return file;
    }

    public void saveRegion(long id, String kind, int x, int z, InputStream in, SecurityUser user) throws IOException {
        WorldChange change = requireEditable(id, user);
        Position region = new Position(x, z);

        if (!ChangeStorage.KINDS.contains(kind) || !change.getArea().regions().contains(region)) {
            throw new WorldTaskException(WorldErrorCode.INVALID_FILE, "予約した範囲のファイルではありません");
        }
        requireSnapshot(change);
        storage.saveRegion(id, kind, region, in);
    }

    /** 送り直す前に、前回のファイルを取り除く */
    public void clearUpload(long id, SecurityUser user) throws IOException {
        requireEditable(id, user);
        storage.clearUpload(id);
        storage.clearImages(id);
    }

    public void addImage(long id, byte[] bytes, SecurityUser user) throws IOException {
        requireEditable(id, user);
        storage.addImage(id, bytes);
    }

    public Path getImage(long id, String name) throws IOException {
        return storage.image(id, name);
    }

    /** 変更前後を見比べる画像。name は before / after / changes */
    public Path getPreview(long id, String name) throws IOException {
        return preview.image(id, name);
    }

    public void submit(long id, String comment, SecurityUser user) throws IOException {
        requireSnapshot(requireEditable(id, user));

        runner.start(WorldOperation.CHECK, () -> {
            WorldChange change = requireEditable(id, user);
            change.setStatus(Status.CHECKING); // 確認中に中身を差し替えられないようにする
            change.setComment(comment);
            repository.save(change);

            Throwable failure = null;
            try {
                inspector.inspect(change, WorldSnapshot.dataVersion(requireWorld()));
                updateConflicts(List.of(change));
                preview.create(change);
            } catch (Throwable e) {
                failure = e;
                throw e;
            } finally {
                change.setStatus(failure == null ? Status.SUBMITTED : Status.RESERVED);
                if (failure == null) change.setSubmittedAt(Instant.now());
                repository.save(change);
                if (failure == null) {
                    notifyReviewers(change);
                } else {
                    notifyAuthor(NotificationType.CHANGE_CHECK_FAILED, change, null,
                            WorldTaskRunner.codeOf(failure).name());
                }
            }
        });
    }

    /** 申請をやめて、範囲の予約を解除する */
    public void cancel(long id, SecurityUser user) throws IOException {
        if (!find(id).isAuthor(user.getUser()) && !roles.hasRole(user, "ADMIN")) throw denied();

        runner.runExclusively(() -> {
            WorldChange change = find(id);
            requireStatus(change, Status.RESERVED, Status.SUBMITTED, Status.APPROVED);
            repository.delete(change);
            markHandled(change);
            notifyAuthor(NotificationType.CHANGE_CANCELLED, change, user.getUser(), null);
            return FileSystemUtils.deleteRecursively(storage.dir(id));
        });
    }

    // ===== 承認する人 =====

    public void review(long id, boolean approve, String comment, SecurityUser user) throws IOException {
        runner.runExclusively(() -> {
            WorldChange change = find(id);
            if (change.isAuthor(user.getUser())) throw new AccessDeniedException("自分の申請は承認できません");
            requireStatus(change, Status.SUBMITTED);

            change.setStatus(approve ? Status.APPROVED : Status.RESERVED);
            change.setReviewer(user.getUser());
            change.setReviewComment(comment);
            change.setReviewedAt(Instant.now());
            repository.save(change);

            markHandled(change);
            notifyAuthor(approve ? NotificationType.CHANGE_APPROVED : NotificationType.CHANGE_RETURNED,
                    change, user.getUser(), comment);
            if (approve) {
                events.publishEvent(NotificationEvent.toRole(
                        NotificationType.CHANGE_READY, id, change.getTitle(), user.getUser()));
            }
            return null;
        });
    }

    /** サーバー側の変更との重なりを、今のワールドで調べ直す */
    public void startConflictCheck(long id) throws IOException {
        requireStatus(find(id), Status.SUBMITTED, Status.APPROVED);

        runner.start(WorldOperation.CHECK, () -> {
            WorldChange change = find(id);
            requireStatus(change, Status.SUBMITTED, Status.APPROVED);
            requireNoNewConflicts(List.of(change));
        });
    }

    // ===== 反映する人 =====

    /** 承認済みの申請をまとめて取り込む。サーバーの停止は 1 回で済む */
    public void startMerge(List<Long> ids) throws IOException {
        if (ids == null || ids.isEmpty()) throw invalidState();
        for (long id : ids) requireStatus(find(id), Status.APPROVED);

        runner.start(WorldOperation.MERGE, () -> {
            List<WorldChange> changes = new ArrayList<>();
            for (long id : new TreeSet<>(ids)) {
                WorldChange change = find(id);
                requireStatus(change, Status.APPROVED);
                changes.add(change);
            }

            // サーバーを止める前に確かめ、だめなら止めずに中止する
            requireNoNewConflicts(changes);

            runner.whileStopped("承認された変更を反映する", () -> applyChanges(changes, Status.MERGED, change ->
                    replacer.merge(change, inspector.mergeTargets(change))));

            for (WorldChange change : changes) {
                storage.clearUpload(change.getId());
                Files.deleteIfExists(storage.snapshot(change.getId()));
            }
        });
    }

    public void startRevert(long id) throws IOException {
        requireRevertible(find(id));

        runner.start(WorldOperation.REVERT, () -> {
            WorldChange change = find(id);
            requireRevertible(change);
            runner.whileStopped("反映した変更を取り消す", () ->
                    applyChanges(List.of(change), Status.REVERTED, replacer::revert));
        });
    }

    private interface Replacement {
        void apply(WorldChange change) throws IOException;
    }

    /** 1 つでも失敗したら、ワールドも申請の状態もすべて元のままにする */
    private void applyChanges(List<WorldChange> changes, Status status, Replacement replacement) throws IOException {
        try {
            for (WorldChange change : changes) {
                replacement.apply(change);
                change.setStatus(status);
                if (status == Status.MERGED) change.setMergedAt(Instant.now());
            }
            repository.saveAll(changes);
        } catch (Exception e) {
            LOGGER.error("反映に失敗したため、元に戻します", e);
            replacer.rollback();
            throw e;
        }
        replacer.commit();
        for (WorldChange change : changes) {
            markHandled(change);
            notifyAuthor(status == Status.MERGED ? NotificationType.CHANGE_MERGED : NotificationType.CHANGE_REVERTED,
                    change, null, null);
        }
        runner.log(status == Status.MERGED ? "承認された変更を反映しました。" : "反映した変更を取り消しました。");
    }

    /** 承認した後に、重なる範囲でサーバー側がさらに変わっていたら、承認待ちに戻して見直してもらう */
    private void requireNoNewConflicts(List<WorldChange> changes) throws Exception {
        List<Set<String>> known = changes.stream().map(WorldChangeService::conflictSet).toList();
        updateConflicts(changes);

        boolean needsReview = false;
        for (int i = 0; i < changes.size(); i++) {
            WorldChange change = changes.get(i);
            boolean reopened = change.getStatus() == Status.APPROVED && !known.get(i).containsAll(conflictSet(change));
            if (reopened) {
                change.setStatus(Status.SUBMITTED);
                needsReview = true;
            }
            repository.save(change);
            if (reopened) {
                markHandled(change); // 反映待ちではなくなった
                notifyAuthor(NotificationType.CHANGE_REOPENED, change, null, null);
                notifyReviewers(change);
            }
        }
        if (needsReview) {
            throw new WorldTaskException(WorldErrorCode.CONFLICT, "承認後に、サーバー側でも同じ範囲が変更されています");
        }
    }

    private static Set<String> conflictSet(WorldChange change) {
        return Arrays.stream(change.getConflicts().split(","))
                .filter(text -> !text.isEmpty())
                .collect(Collectors.toSet());
    }

    private void updateConflicts(List<WorldChange> changes) throws Exception {
        Path world = requireWorld();
        Path copies = Files.createTempDirectory(storage.dir(changes.getFirst().getId()), "current");

        try {
            // 保存を止める時間を短くするため、コピーだけ先に済ませて後から比べる
            runner.whileSavingPaused(() -> {
                for (WorldChange change : changes) {
                    Path dimension = world.resolve(change.getDimension().folder());
                    Path copy = copies.resolve(change.getId().toString());
                    Files.createDirectories(copy.resolve("region"));

                    for (Position region : change.getArea().regions()) {
                        Path file = ChangeStorage.regionFile(dimension, "region", region);
                        if (Files.exists(file)) Files.copy(file, ChangeStorage.regionFile(copy, "region", region));
                    }
                }
            });

            for (WorldChange change : changes) {
                change.setConflicts(String.join(",",
                        inspector.findConflicts(change, copies.resolve(change.getId().toString()))));
            }
        } finally {
            FileSystemUtils.deleteRecursively(copies);
        }
    }

    // ===== 全上書き =====

    /** 予約や申請が残っているもの。全上書きをすると取り下げられる */
    public List<WorldChange> findActive() {
        return repository.findByStatusIn(ACTIVE);
    }

    /**
     * 元にした地形が無くなるため、進行中の申請は取り下げ、反映済みのものは取り消せなくする。
     * 変えるのは DB だけで、取り下げた申請の ID を返す。ファイルは確定した後に deleteFiles で消す。
     */
    public List<Long> closeForOverride() {
        List<WorldChange> active = findActive();
        repository.deleteAll(active);
        for (WorldChange change : active) {
            markHandled(change);
            notifyAuthor(NotificationType.CHANGE_WITHDRAWN, change, null, null);
        }

        List<WorldChange> merged = repository.findByStatusIn(List.of(Status.MERGED)).stream()
                .filter(change -> change.getOverriddenAt() == null)
                .toList();
        merged.forEach(change -> change.setOverriddenAt(Instant.now()));
        repository.saveAll(merged);

        return active.stream().map(WorldChange::getId).toList();
    }

    public void deleteFiles(List<Long> ids) {
        for (long id : ids) {
            try {
                FileSystemUtils.deleteRecursively(storage.dir(id));
            } catch (IOException e) {
                LOGGER.warn("取り下げた申請 {} のファイルを削除できませんでした", id, e);
            }
        }
    }

    // ===== 通知 =====

    private void notifyReviewers(WorldChange change) {
        events.publishEvent(NotificationEvent.toRole(
                NotificationType.CHANGE_SUBMITTED, change.getId(), change.getTitle(), change.getAuthor()));
    }

    private void notifyAuthor(NotificationType type, WorldChange change, User actor, String detail) {
        events.publishEvent(NotificationEvent.toUser(
                type, change.getAuthor(), change.getId(), change.getTitle(), actor, detail));
    }

    private void markHandled(WorldChange change) {
        events.publishEvent(new TargetHandledEvent(Target.CHANGE, change.getId()));
    }

    // ===== 共通 =====

    private void requireRevertible(WorldChange change) {
        requireStatus(change, Status.MERGED);
        if (change.getOverriddenAt() != null) throw invalidState();

        boolean covered = repository.findByStatusIn(List.of(Status.MERGED)).stream()
                .anyMatch(other -> other.getMergedAt().isAfter(change.getMergedAt()) && change.overlaps(other));
        if (covered) {
            throw new WorldTaskException(WorldErrorCode.OVERLAP, "同じ範囲に、後から反映した変更があります");
        }
    }

    private Path requireWorld() throws IOException {
        Path world = worldLocator.worldDir();
        if (!Files.isRegularFile(world.resolve("level.dat"))) {
            throw new WorldTaskException(WorldErrorCode.WORLD_NOT_FOUND, "ワールドが見つかりません");
        }
        return world;
    }

    private WorldChange requireEditable(long id, SecurityUser user) throws IOException {
        WorldChange change = find(id);
        if (!change.isAuthor(user.getUser())) throw denied();
        requireStatus(change, Status.RESERVED);
        return change;
    }

    private static void requireSnapshot(WorldChange change) {
        if (change.getSnapshotAt() == null) {
            throw new WorldTaskException(WorldErrorCode.NO_SNAPSHOT, "先にワールドを書き出してください");
        }
    }

    private static void requireStatus(WorldChange change, Status... allowed) {
        if (!List.of(allowed).contains(change.getStatus())) throw invalidState();
    }

    private WorldChange find(long id) throws IOException {
        return repository.findById(id).orElseThrow(() -> new NoSuchFileException("change " + id));
    }

    private static WorldTaskException invalidState() {
        return new WorldTaskException(WorldErrorCode.INVALID_STATE, "申請の状態が変わっています");
    }

    private static AccessDeniedException denied() {
        return new AccessDeniedException("この申請を操作する権限がありません");
    }
}
