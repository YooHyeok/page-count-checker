package com.yoohyeok.pagecheck;

import com.yoohyeok.pagecheck.config.CheckerProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(CheckerProperties.class)
public class PageCheckApplication {

    public static void main(String[] args) {
        System.exit(SpringApplication.exit(SpringApplication.run(PageCheckApplication.class, args)));
    }
}
