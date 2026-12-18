package com.yoohyeok.pagecheck.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.file.Path;
import java.util.List;

@ConfigurationProperties("checker")
public record CheckerProperties(
        @DefaultValue("./work") Path workDir,
        @DefaultValue("요약") List<String> excludeSheets,
        @DefaultValue("false") boolean textReference,
        @DefaultValue Convert convert) {

    /** 변환기 경로·시간 제한은 각 변환기가 직접 읽는다 */
    public record Convert(
            @DefaultValue("4") int maxConcurrent,
            @DefaultValue("false") boolean overwrite) {
    }

    public Path inputDir() {
        return workDir.resolve("input");
    }

    public Path referenceDir() {
        return workDir.resolve("reference");
    }

    public Path flattenDir() {
        return workDir.resolve("stage1-flatten");
    }

    public Path filterDir() {
        return workDir.resolve("stage2-filter");
    }

    public Path pdfDir() {
        return workDir.resolve("stage3-pdf");
    }

    /** 변환 중간 파일(원본 사본·변환기 로그) */
    public Path convertWorkDir() {
        return workDir.resolve("stage3-work").toAbsolutePath().normalize();
    }

    public Path resultDir() {
        return workDir.resolve("result");
    }
}
