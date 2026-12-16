package com.yoohyeok.pagecheck;

import com.yoohyeok.pagecheck.stage.ConvertStage;
import com.yoohyeok.pagecheck.stage.FilterStage;
import com.yoohyeok.pagecheck.stage.FlattenStage;
import com.yoohyeok.pagecheck.stage.ReportStage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ExitCodeGenerator;
import org.springframework.stereotype.Component;

import java.util.List;

/** 명령줄 인자로 받은 단계 하나를 실행한다. 여러 단계를 잇는 것은 Gradle 의 runAll 이 맡는다 */
@Component
public class StageRunner implements ApplicationRunner, ExitCodeGenerator {

    private static final Logger log = LoggerFactory.getLogger(StageRunner.class);

    private final FlattenStage flattenStage;
    private final FilterStage filterStage;
    private final ConvertStage convertStage;
    private final ReportStage reportStage;

    private int exitCode = 0;

    public StageRunner(FlattenStage flattenStage, FilterStage filterStage,
                       ConvertStage convertStage, ReportStage reportStage) {
        this.flattenStage = flattenStage;
        this.filterStage = filterStage;
        this.convertStage = convertStage;
        this.reportStage = reportStage;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<String> stages = args.getNonOptionArgs();
        String stage = stages.size() == 1 ? stages.get(0) : "";
        try {
            switch (stage) {
                case "flatten" -> flattenStage.run();
                case "filter" -> filterStage.run();
                case "convert" -> convertStage.run();
                case "report" -> reportStage.run();
                default -> {
                    log.error("단계를 하나 지정하세요: flatten | filter | convert | report");
                    exitCode = 2;
                }
            }
        } catch (StageException e) {
            log.error("중단: {}", e.getMessage());
            exitCode = 1;
        } catch (Exception e) {
            log.error("중단: 예기치 않은 오류", e);
            exitCode = 1;
        }
    }

    @Override
    public int getExitCode() {
        return exitCode;
    }
}
