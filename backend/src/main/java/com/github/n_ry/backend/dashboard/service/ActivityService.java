package com.github.n_ry.backend.dashboard.service;

import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.dashboard.Repository.DashboardRepository;
import com.github.n_ry.backend.dashboard.dto.ActivityItem;
import com.github.n_ry.backend.dashboard.dto.ActivityItem.Type;
import com.github.n_ry.backend.dashboard.dto.ActivityOverview;
import com.github.n_ry.backend.dashboard.dto.ActivityRow;
import com.github.n_ry.backend.storage.service.FileAccessPolicy;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 全員分の制作の記録。専用のテーブルは持たず、各機能に残っている日時から組み立てる。
 * そのため、削除したファイルや取り下げた申請は過去の件数からも消え、出し直した申請は最後の日時だけが残る。
 */
@Service
public class ActivityService {
    /** 日の区切り。バックエンドの動く場所や利用者の地域によらず、全員に同じ件数を見せる */
    static final ZoneId ZONE = ZoneId.of("Asia/Tokyo");
    /** 画面では先頭だけを表示し、残りは利用者が開いたときに見せる */
    private static final int RECENT_LIMIT = 50;

    private final DashboardRepository repository;

    public ActivityService(DashboardRepository repository) {
        this.repository = repository;
    }

    /** 今日までの 1 年分 */
    public ActivityOverview getOverview(SecurityUser user) {
        LocalDate to = LocalDate.now(ZONE);
        LocalDate from = to.minusYears(1).plusDays(1);
        List<ActivityItem> items = find(from, to, user);

        Map<LocalDate, Long> days = items.stream().collect(Collectors.groupingBy(
                item -> LocalDate.ofInstant(item.at(), ZONE), TreeMap::new, Collectors.counting()
        ));
        return new ActivityOverview(from, to, days, items.stream().limit(RECENT_LIMIT).toList());
    }

    public List<ActivityItem> getDay(LocalDate date, SecurityUser user) {
        return find(date, date, user);
    }

    /** from から to まで（両端を含む）を新しい順に返す */
    private List<ActivityItem> find(LocalDate from, LocalDate to, SecurityUser user) {
        Instant start = from.atStartOfDay(ZONE).toInstant();
        Instant end = to.plusDays(1).atStartOfDay(ZONE).toInstant();

        return Stream.of(
                items(Type.FILE_UPLOADED, repository.findUploads(
                        toUploadedAt(start), toUploadedAt(end), user.getUser().getId(), FileAccessPolicy.isAdmin(user)
                )),
                items(Type.CHANGE_SUBMITTED, repository.findSubmittedChanges(start, end)),
                items(Type.CHANGE_MERGED, repository.findMergedChanges(start, end)),
                items(Type.WORLD_OVERRIDDEN, repository.findAppliedOverrides(start, end))
        ).flatMap(stream -> stream).sorted(Comparator.comparing(ActivityItem::at).reversed()).toList();
    }

    private static Stream<ActivityItem> items(Type type, List<ActivityRow> rows) {
        return rows.stream().map(row -> row.toItem(type));
    }

    // ActivityRow と同じく、アップロード日時はバックエンドの現地時刻で比べる
    private static LocalDateTime toUploadedAt(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }
}
