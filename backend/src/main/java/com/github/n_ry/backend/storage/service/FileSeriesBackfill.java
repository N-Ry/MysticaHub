package com.github.n_ry.backend.storage.service;

import com.github.n_ry.backend.storage.repository.FileMetadataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 版のまとまり（series_id）ができる前のファイルに、起動時に値を入れる。
 * ddl-auto=update では列は足されても既存の行は空のままのため、ここで埋める
 */
@Component
public class FileSeriesBackfill implements ApplicationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(FileSeriesBackfill.class);

    private final FileMetadataRepository files;

    public FileSeriesBackfill(FileMetadataRepository files) {
        this.files = files;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int filled = files.fillMissingSeries();
        if (filled > 0) {
            LOGGER.info("Filled series of {} files", filled);
        }
    }
}
