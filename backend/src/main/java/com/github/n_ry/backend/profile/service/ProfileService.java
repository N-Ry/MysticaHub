package com.github.n_ry.backend.profile.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.AccountException;
import com.github.n_ry.backend.auth.service.RoleChecker;
import com.github.n_ry.backend.profile.dto.ProfileRequest;
import com.github.n_ry.backend.profile.dto.ProfileResponse;
import com.github.n_ry.backend.profile.model.UserAvatar;
import com.github.n_ry.backend.profile.repository.UserAvatarRepository;
import com.github.n_ry.backend.storage.dto.FileFilterDto;
import com.github.n_ry.backend.storage.dto.FileResponse;
import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import com.github.n_ry.backend.storage.service.StorageService;
import com.github.n_ry.backend.user.model.User;
import com.github.n_ry.backend.user.model.Username;
import com.github.n_ry.backend.user.repository.UserRepository;
import com.github.n_ry.backend.world_change.model.WorldChange;
import com.github.n_ry.backend.world_change.repository.WorldChangeRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

@Service
public class ProfileService {
    private static final int RECENT_FILES = 5;

    /** 以下の 2 つはフロントエンドの utils/profileLink.js と揃える */
    private static final int MAX_LINKS = 5;
    private static final int MAX_LINK_LENGTH = 200;

    /** 以下の 2 つはフロントエンドの utils/username.js と揃える */
    private static final int MAX_BIO_LENGTH = 200;
    private static final Pattern MINECRAFT_NAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    private final UserRepository userRepository;
    private final UserAvatarRepository avatarRepository;
    private final FileMetadataRepository fileRepository;
    private final WorldChangeRepository changeRepository;
    private final StorageService storageService;
    private final RoleChecker roles;

    public ProfileService(
            UserRepository userRepository,
            UserAvatarRepository avatarRepository,
            FileMetadataRepository fileRepository,
            WorldChangeRepository changeRepository,
            StorageService storageService,
            RoleChecker roles
    ) {
        this.userRepository = userRepository;
        this.avatarRepository = avatarRepository;
        this.fileRepository = fileRepository;
        this.changeRepository = changeRepository;
        this.storageService = storageService;
        this.roles = roles;
    }

    @Transactional(readOnly = true)
    public Optional<ProfileResponse> find(String username, SecurityUser currentUser) {
        return findVisible(username, currentUser).map(user -> toResponse(user, currentUser));
    }

    @Transactional(readOnly = true)
    public Optional<byte[]> findAvatar(String username, SecurityUser currentUser) {
        return findVisible(username, currentUser)
                .flatMap(user -> avatarRepository.findById(user.getId()))
                .map(UserAvatar::getImage);
    }

    /** 変更後のアイコンの URL を返す */
    @Transactional
    public String updateAvatar(byte[] source, SecurityUser currentUser) {
        byte[] image = AvatarImage.normalize(source);
        User user = currentUser.getUser();
        long version = System.currentTimeMillis();

        // 列の更新は、まだ DB に書かれていない変更を破棄するため、画像の保存より先に行う
        userRepository.updateAvatarVersion(user.getId(), version);
        avatarRepository.save(new UserAvatar(user.getId(), image));

        // セッションが持つユーザー情報にも反映する
        user.setAvatarVersion(version);
        return user.getAvatarUrl();
    }

    @Transactional
    public void deleteAvatar(SecurityUser currentUser) {
        User user = currentUser.getUser();
        userRepository.updateAvatarVersion(user.getId(), null);
        avatarRepository.deleteById(user.getId());
        user.setAvatarVersion(null);
    }

    @Transactional
    public void update(ProfileRequest request, SecurityUser currentUser) {
        String bio = blankToNull(request.bio());
        if (bio != null && bio.length() > MAX_BIO_LENGTH) {
            throw new AccountException(AccountException.Code.INVALID_BIO);
        }

        String minecraftName = blankToNull(request.minecraftName());
        if (minecraftName != null && !MINECRAFT_NAME.matcher(minecraftName).matches()) {
            throw new AccountException(AccountException.Code.INVALID_MINECRAFT_NAME);
        }

        userRepository.updateProfile(
                currentUser.getUser().getId(), bio, minecraftName, toLinks(request.links()), request.emailPublic()
        );
    }

    /** 承認前のユーザーは、管理者にだけ見せる */
    private Optional<User> findVisible(String username, SecurityUser currentUser) {
        return userRepository.findByUsername(Username.normalize(username))
                .filter(user -> user.isEnabled() || roles.hasRole(currentUser, "ADMIN"));
    }

    private static String toLinks(List<String> values) {
        if (values == null) return null;

        List<String> links = values.stream()
                .map(ProfileService::blankToNull)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (links.size() > MAX_LINKS || !links.stream().allMatch(ProfileService::isLink)) {
            throw new AccountException(AccountException.Code.INVALID_LINK);
        }
        return links.isEmpty() ? null : String.join("\n", links);
    }

    /** ほかの利用者が開くリンクになるため、javascript: などや、移動先を誤解させる user@host の形は受け付けない */
    private static boolean isLink(String value) {
        if (value.length() > MAX_LINK_LENGTH) return false;

        try {
            URI uri = new URI(value);
            return ("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    && uri.getHost() != null && uri.getRawUserInfo() == null;
        } catch (URISyntaxException e) {
            return false;
        }
    }

    private ProfileResponse toResponse(User user, SecurityUser currentUser) {
        Long id = user.getId();
        boolean own = id.equals(currentUser.getUser().getId());

        ProfileResponse.Stats stats = new ProfileResponse.Stats(
                fileRepository.countPublicByUser(id),
                changeRepository.countByAuthorIdAndStatus(id, WorldChange.Status.MERGED),
                changeRepository.sumChangedBlocks(id, WorldChange.Status.MERGED)
        );

        // 見る人が閲覧できるファイルだけに絞られる
        List<FileResponse> files = storageService.searchFiles(
                "id", "DESC", "", new FileFilterDto(null, null, null, user.getUsername()), 0, RECENT_FILES, currentUser
        ).getContent();

        List<ProfileResponse.Change> changes = changeRepository.findTop5ByAuthorIdOrderByIdDesc(id).stream()
                .map(ProfileResponse.Change::from)
                .toList();

        return ProfileResponse.from(user, own, stats, files, changes);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
