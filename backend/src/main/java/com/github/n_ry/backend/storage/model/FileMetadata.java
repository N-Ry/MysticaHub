package com.github.n_ry.backend.storage.model;

import com.github.n_ry.backend.project.model.Project;
import com.github.n_ry.backend.user.model.User;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Setter
@Getter
@Table(name = "files")
@NoArgsConstructor
public class FileMetadata {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String url;

    @Column(nullable = false)
    private String messageId;

    @Column(nullable = false)
    private String name;

    private String mimeType;
    private Long size;

    private LocalDateTime uploadedAt;

    private Boolean isPublic = true;

    private Integer version;

    /**
     * 同じファイルの版をまとめる ID。最初の版の ID を使う。
     * 名前が変わっても版のつながりを保つため、名前ではなくこの列でまとめる
     */
    private Long seriesId;

    @OneToOne(fetch = FetchType.LAZY)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    private Project project;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(columnDefinition = "text[]")
    private List<String> tags;

    private String comment;

    @Builder
    public FileMetadata(
            String name,
            String url,
            String messageId,
            User user,
            Project project,
            String mimeType,
            Long size,
            Boolean isPublic,
            Integer version,
            Long seriesId,
            List<String> tags,
            String comment
    ) {
        this.name = name;
        this.url = url;
        this.messageId = messageId;
        this.user = user;
        this.project = project;
        this.mimeType = mimeType;
        this.size = size;
        this.isPublic = isPublic;
        this.version = version;
        this.seriesId = seriesId;
        this.tags = tags;
        this.comment = comment;
    }

    /** series_id ができる前のファイルで、まだ埋めていなければ自分の ID */
    public Long resolveSeriesId() {
        return seriesId != null ? seriesId : id;
    }

    @PrePersist
    public void onCreate() {
        uploadedAt = LocalDateTime.now();
    }
}
