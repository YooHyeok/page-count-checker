import java.security.MessageDigest

plugins {
    java
    id("org.springframework.boot") version "4.1.1"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.yoohyeok"
version = "1.0.0"

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter")
    // 쪽수를 비교할 대상 시스템과 같은 버전을 쓴다
    implementation("org.apache.pdfbox:pdfbox:3.0.8")
    implementation("org.apache.poi:poi-ooxml:5.5.1")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.compilerArgs.add("-parameters")
}

tasks.bootJar {
    archiveFileName.set("page-count-checker.jar")
}

tasks.jar {
    enabled = false
}

tasks.test {
    useJUnitPlatform()
}

/*
 * 단계 실행·삭제 태스크
 *
 * -PworkDir=경로   작업 폴더를 바꾼다(기본: 프로젝트의 work)
 * -PtoolsDir=경로  변환 프로그램 폴더를 바꾼다(기본: 프로젝트의 tools)
 * -Pthreads=개수   3단계에서 동시에 변환할 문서 수(기본: gradle.properties 의 threads)
 */
val workDir = file(providers.gradleProperty("workDir").getOrElse("work"))
val toolsDir = file(providers.gradleProperty("toolsDir").getOrElse("tools"))
val threads = providers.gradleProperty("threads").getOrElse("4")
val soffice = toolsDir.resolve("libreoffice/program/soffice.com")
val rhwp = toolsDir.resolve("rhwp/rhwp.exe")

val groupSetup = "0단계 준비"
val group1 = "1단계 평탄화"
val group2 = "2단계 필터링"
val group3 = "3단계 PDF 변환"
val group4 = "4단계 엑셀"
val groupAll = "통합"

/** 받아서 체크섬까지 맞으면 그 파일을, 이미 받아 둔 것이 맞으면 다시 받지 않고 돌려준다 */
fun download(url: String, sha256: String): File {
    val target = layout.buildDirectory.file("downloads/${url.substringAfterLast('/')}").get().asFile
    if (!target.isFile || sha256Of(target) != sha256) {
        target.parentFile.mkdirs()
        logger.lifecycle("내려받는 중: $url")
        uri(url).toURL().openStream().use { input -> target.outputStream().use { input.copyTo(it) } }
        check(sha256Of(target) == sha256) { "내려받은 파일의 체크섬이 다릅니다: $target" }
    }
    return target
}

fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(1 shl 16)
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            digest.update(buffer, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

tasks.register("setupTools") {
    group = groupSetup
    description = "PDF 변환 프로그램(LibreOffice, rhwp)을 tools 폴더에 받아 푼다(윈도우, 최초 1회, 인터넷 필요)"
    doLast {
        if (!rhwp.isFile) {
            val zip = download(
                "https://github.com/edwardkim/rhwp/releases/download/v0.9.1/rhwp-v0.9.1-windows-x86_64.zip",
                "2214c5b07408f18417e450e6e8f44a9f0a4cd917b09839f3ec3577ba19945c9c"
            )
            copy {
                from(zipTree(zip))
                into(toolsDir)
            }
        }
        if (!soffice.isFile) {
            val msi = download(
                "https://download.documentfoundation.org/libreoffice/stable/25.8.7/win/x86_64/LibreOffice_25.8.7_Win_x86-64.msi",
                "ecdb65e76f5e91dc198b8c8dce5b5d6e1eb12fea6023553e52b591afd10b619d"
            )
            // /a 는 시스템에 설치하지 않고 폴더에 풀기만 한다
            val target = toolsDir.resolve("libreoffice")
            val exit = ProcessBuilder("msiexec", "/a", msi.path, "/qn", "TARGETDIR=${target.path}").start().waitFor()
            check(exit == 0 && soffice.isFile) { "LibreOffice 를 풀지 못했습니다(msiexec exit=$exit)" }
        }
        logger.lifecycle("준비 완료: $toolsDir")
    }
}

fun registerStage(name: String, stage: String, groupName: String, summary: String) =
    tasks.register<JavaExec>(name) {
        group = groupName
        description = summary
        classpath(tasks.bootJar)
        mainClass.set("org.springframework.boot.loader.launch.JarLauncher")
        args(stage, "--checker.work-dir=$workDir")
    }

/**
 * 단계 결과를 지우는 태스크. work 바로 아래의 그 단계 폴더와 보관본(_이전_)만 지운다.
 * 원본인 input, reference 는 어떤 태스크도 지우지 않는다.
 */
fun registerClean(name: String, folders: List<String>, groupName: String, summary: String) =
    tasks.register<Delete>(name) {
        group = groupName
        description = summary
        delete(provider {
            workDir.listFiles { f ->
                f.isDirectory && folders.any { f.name == it || f.name.startsWith("${it}_이전_") }
            }?.toList() ?: emptyList<File>()
        })
    }

val stage1Flatten = registerStage("stage1Flatten", "flatten", group1, "input 의 모든 파일을 확장자별 폴더로 모은다")
val stage2Filter = registerStage("stage2Filter", "filter", group2, "근거문서와 이름이 같은 파일만 고른다")
val stage2FilterText = registerStage("stage2FilterText", "filter", group2, "엑셀 대신 reference 의 텍스트 파일(한 줄에 제목 하나)로 고른다")
stage2FilterText.configure {
    args("--checker.text-reference=true")
    mustRunAfter(stage1Flatten)
}
val stage3Convert = registerStage("stage3Convert", "convert", group3, "고른 파일을 PDF 로 바꾼다")
stage3Convert.configure {
    args("--checker.convert.soffice-path=$soffice", "--checker.convert.rhwp-path=$rhwp",
        "--checker.convert.max-concurrent=$threads")
    doFirst {
        check((threads.toIntOrNull() ?: 0) >= 1) { "threads 는 1 이상의 숫자여야 합니다: $threads" }
        check(soffice.isFile && rhwp.isFile) { "변환 프로그램이 없습니다. 먼저 setupTools 를 실행하세요: $toolsDir" }
    }
}
val stage4Report = registerStage("stage4Report", "report", group4, "PDF 쪽수를 세어 검증 엑셀을 만든다")

val stage1Clean = registerClean("stage1Clean", listOf("stage1-flatten"), group1, "1단계 결과 폴더를 지운다")
val stage2Clean = registerClean("stage2Clean", listOf("stage2-filter"), group2, "2단계 결과 폴더를 지운다")
val stage3Clean = registerClean("stage3Clean", listOf("stage3-pdf", "stage3-work"), group3, "3단계 결과와 중간 파일을 지운다")
val stage4Clean = registerClean("stage4Clean", listOf("result"), group4, "결과 엑셀을 지운다(직접 적은 원본 페이지수도 사라진다)")
val stages = listOf(stage1Flatten, stage2Filter, stage3Convert, stage4Report)
val cleans = listOf(stage1Clean, stage2Clean, stage3Clean, stage4Clean)

// 순서만 정한다 — 한 단계를 따로 실행할 때 앞 단계까지 끌려 오지 않는다
stages.zipWithNext { before, after -> after.configure { mustRunAfter(before) } }
stage3Convert.configure { mustRunAfter(stage2FilterText) }
(stages + stage2FilterText).forEach { stage -> stage.configure { mustRunAfter(cleans) } }

tasks.register("runAll") {
    group = groupAll
    description = "1~4단계를 차례로 실행한다"
    dependsOn(stages)
}

tasks.register("cleanStages") {
    group = groupAll
    description = "1~3단계 결과 폴더를 지운다(결과 엑셀은 남긴다)"
    dependsOn(stage1Clean, stage2Clean, stage3Clean)
}

tasks.register("cleanStagesAndResult") {
    group = groupAll
    description = "1~3단계 결과 폴더와 결과 엑셀까지 모두 지운다"
    dependsOn(cleans)
}

/**
 * 윈도우 알림창을 띄우고 확인을 누를 때까지 기다린다.
 * 본문은 환경변수로 넘긴다 — 명령줄 인자로 주면 따옴표·줄바꿈에서 깨진다.
 * 창을 띄우지 못해도 빌드는 실패시키지 않는다.
 */
fun alertBox(title: String, message: String) {
    try {
        val script = "Add-Type -AssemblyName System.Windows.Forms; " +
            "[System.Windows.Forms.MessageBox]::Show(\$env:ALERT_MESSAGE, \$env:ALERT_TITLE, 'OK', 'Information', " +
            "'Button1', 'ServiceNotification') | Out-Null"
        val builder = ProcessBuilder("powershell", "-NoProfile", "-STA", "-Command", script)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
        builder.environment()["ALERT_TITLE"] = title
        builder.environment()["ALERT_MESSAGE"] = message
        builder.start().waitFor()
    } catch (e: java.io.IOException) {
        logger.lifecycle("(알림창을 띄우지 못했습니다: ${e.message})")
    }
}

// 직접 실행한 태스크만 알린다 — runAll 같은 묶음은 안의 단계마다 뜨지 않고 끝에 한 번만 뜬다
(listOf("setupTools", "stage2FilterText", "runAll", "cleanStages", "cleanStagesAndResult")
    + stages.map { it.name } + cleans.map { it.name }).forEach { taskName ->
    tasks.named(taskName) {
        doLast {
            if (gradle.startParameter.taskNames.any { it.substringAfterLast(':') == name }) {
                alertBox("IntelliJ Gradle Task: $group > $name", "$name 작업이 완료되었습니다.")
            }
        }
    }
}
