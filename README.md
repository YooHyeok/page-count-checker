# page-count-checker

정확도테스트 엑셀의 근거문서를 원본 폴더에서 찾아 PDF 로 바꾸고, 쪽수를 검증 엑셀로 만든다. 윈도우 PC 에서 바로 실행한다.

## 준비

1. JDK 21 이 필요하다. 명령줄에서 실행하면 `JAVA_HOME` 을 JDK 21 로 잡는다.
2. `setupTools` 를 한 번 실행한다. PDF 변환 프로그램(LibreOffice 25.8.7, rhwp 0.9.1)을 `tools/` 에 받아 푼다. 시스템에 설치하지는 않는다.
3. `work/input/` 폴더를 만들고 원본 폴더를 통째로 넣는다(하위 구조는 상관없다).
4. `work/reference/` 폴더를 만들고 정확도테스트 엑셀을 **1개만** 넣는다. `요약` 을 뺀 모든 시트의 `근거문서` 열을 읽는다.

## 실행

IntelliJ 의 Gradle 창에서 단계별 그룹을 열어 더블클릭하거나 `gradlew.bat 태스크명` 으로 실행한다.

| 그룹 | 실행 | 삭제 | 결과 |
|---|---|---|---|
| 0단계 준비 | `setupTools` | | `tools/` |
| 1단계 평탄화 | `stage1Flatten` | `stage1Clean` | `work/stage1-flatten/<확장자>/`, `_평탄화목록.xlsx`, `_파일명목록.txt` |
| 2단계 필터링 | `stage2Filter` | `stage2Clean` | `work/stage2-filter/<확장자>/`, `_필터결과.xlsx`(매칭·미발견·중복) |
| 3단계 PDF 변환 | `stage3Convert` | `stage3Clean` | `work/stage3-pdf/<확장자>/`, `_변환결과_*.xlsx` |
| 4단계 엑셀 | `stage4Report` | `stage4Clean` | `work/result/페이지수_검증_*.xlsx` |
| 통합 | `runAll` | `cleanStages`(1~3단계), `cleanStagesAndResult`(결과 엑셀까지) | |

- 각 단계는 앞 단계의 **폴더에 실제로 있는 파일**을 읽는다. 눈으로 보고 파일을 빼거나 더한 뒤 다음 단계를 돌리면 그대로 반영된다.
- 1·2단계를 다시 돌리면 이전 폴더는 `_이전_날짜시각` 으로 이름이 바뀌어 남는다. 삭제 태스크는 이 보관본도 함께 지운다.
- 원본이 PDF 면 변환하지 않고 `stage3-pdf/pdf/` 에 복사해 쪽수만 센다. 요약 시트의 일치율에는 넣지 않는다.
- 3단계는 이미 만든 PDF 를 건너뛴다. 원본이 바뀐 파일만 다시 변환한다.
- 3단계의 중간 파일(원본 사본, 변환기 로그)은 `work/stage3-work/` 에 쌓인다. `stage3Clean` 이 함께 지운다.
- 엑셀 대신 텍스트 파일로 고르려면 `work/reference/` 에 `.txt` 를 **1개만** 넣고 `stage2Filter` 대신 `stage2FilterText` 를 실행한다. 한 줄에 문서 제목 하나를 적는다.
- 3단계에서 동시에 변환할 문서 수는 `gradle.properties` 의 `threads` 로 바꾼다.
- `input/`, `reference/` 는 어떤 태스크도 지우지 않는다.

## 규칙

- 이름 비교: 확장자·앞 번호(`1. `)·공백·대소문자·맥의 자모 분리 차이를 무시한다.
- 같은 이름·같은 확장자가 여러 개면 수정일이 가장 최근인 파일을 쓴다.
- 결과 엑셀은 `원본 페이지수` 만 직접 적는다. 적은 줄만 일치·불일치로 센다.
- 평균 오차 페이지수는 **불일치한 문서끼리의** 평균이다.
