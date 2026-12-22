# Hibernate ORM 6.6용 CUBRID 방언 jar (개념 검증)

Hibernate ORM 6.6에서 쓰는 CUBRID 방언을 별도 jar로 만든 것입니다. eGovFrame 5와 Spring Boot 3.5는
Hibernate 6.6을 쓰는데, 6.6에 들어 있는 CUBRID 방언(`org.hibernate.community.dialect.CUBRIDDialect`)에는
CUBRID가 Hibernate main(8.1)에 넣은 수정이 하나도 없습니다. 이 jar는 main의 방언을 6.6의 API에 맞게 옮긴
것입니다.

지금은 개념 검증 단계입니다. 좌표(groupId, artifactId), 패키지 이름, 버전은 임시 값이고, 어디에도 배포하지
않았습니다.

## 이 브랜치

`6.6.12-cubrid`는 Hibernate 6.6.12 태그에 CUBRID용 커밋을 얹은 브랜치입니다. 6.6.12는 eGovFrame 5.0.x(최신
정식 5.0.2)가 쓰는 버전입니다. eGovFrame 5.1.0-Beta-2는 6.6.58을 씁니다. Hibernate 본체와 테스트는 6.6.12
그대로이므로, 테스트 결과가 바뀌면 원인은 CUBRID 엔진, JDBC 드라이버, 이 jar 중 하나입니다.

| 커밋 내용 | 파일 |
|---|---|
| Maven Central 미러. 2026-12-16에 Maven Central이 GitHub 러너에 429(요청 과다)를 돌려줘 빌드가 멈춘 일이 있어서, 6.6.59의 미러 설정과 업스트림이 2026-12-15, 2026-12-16에 6.6 브랜치에 넣은 수정 2건을 가져왔습니다 | `gradle/init.gradle`, `settings.gradle`, `gradle/java-module.gradle`, `tooling/hibernate-gradle-plugin/` |
| 빌드 캐시 서버. 6.6.12가 쓰는 `ge.hibernate.org`는 지금 hibernate.org 홈페이지로 넘어가서, 빌드가 캐시 대신 HTML을 받아 실패합니다. 업스트림이 새 서버(`develocity.commonhaus.dev`)로 바꾼 커밋을 가져왔습니다 | `gradle/gradle-develocity.gradle`, `README.adoc` |
| 컨테이너 도구. 6.6.12의 `docker_db.sh`는 podman이 있으면 podman을 먼저 씁니다. GitHub 러너에는 둘 다 있어서 CI의 `docker` 명령이 컨테이너를 찾지 못하므로, 업스트림이 docker를 먼저 쓰도록 바꾼 커밋을 가져왔습니다 | `docker_db.sh` |
| CUBRID DB 프로필, 컨테이너, 드라이버 | `gradle/databases.gradle`, `docker_db.sh`, `settings.gradle`, `gradle/java-module.gradle` |
| 테스트용 연결 풀: 테스트가 기본 시간대를 바꾸면 연결을 새로 엽니다. 그대로 두면 이전 시간대로 연 연결 때문에 날짜, 시간 테스트가 무더기로 실패합니다 | `hibernate-testing/.../SharedDriverManagerConnectionProviderImpl.java` |
| jar와 샘플 앱 | `cubrid-dialect/` |
| CI | `.github/workflows/cubrid-ci.yml`, `.github/cubrid-ci/` |

커밋 목록은 `git log --oneline 6.6.12..6.6.12-cubrid`로 볼 수 있습니다.

## 쓰는 법

애플리케이션에 CUBRID JDBC 드라이버와 함께 이 jar 하나를 넣습니다.

```xml
<dependency>
	<groupId>org.cubrid</groupId>
	<artifactId>cubrid-hibernate-dialect-66</artifactId>
	<version>0.1.0-SNAPSHOT</version>
	<scope>runtime</scope>
</dependency>
```

Hibernate가 CUBRID에 연결할 때 이 방언을 스스로 고르므로 `hibernate.dialect`는 설정하지 않아도 됩니다.
설정에 `CUBRID`나 Hibernate 5 시절 이름 `org.hibernate.dialect.CUBRIDDialect`(eGovFrame 4의 설정)가 남아
있어도 이 방언이 쓰입니다.

- jar 하나로 Hibernate 6.6.12 이후의 6.6, CUBRID 10.2 이상, Java 17 이상을 지원합니다. Hibernate 7로 올릴
  때는 이 jar를 뺍니다.
- `hibernate-community-dialects`는 필요 없습니다. 두 jar가 함께 있으면 어느 방언이 쓰일지가 클래스 경로
  순서에 달려 있으므로, 그때는 `org.cubrid.hibernate.dialect.CUBRIDDialect`를 직접 지정합니다.

## 담긴 것과 뺀 것

Hibernate main의 `b4823696cea`(2026-12-15)를 기준으로 옮겼습니다. 6.6의 CUBRID 클래스는 쓰지 않았습니다.

| 클래스 | 출처 |
|---|---|
| `CUBRIDDialect`, `CUBRIDSqlAstTranslator`, `CUBRIDAggregateSupport`, `CUBRIDExtractFunction`, `CUBRIDIdentityColumnSupport`, `CUBRIDSequenceSupport` | main의 같은 클래스. 패키지를 바꾸고 6.6의 API에 맞췄습니다 |
| `CUBRIDClobJdbcType` | main의 `CUBRIDDialect` 안에 있는 내부 클래스를 파일로 뺐습니다 |
| `CUBRIDSequenceInformationExtractor` | main이 HHH-20747(2026-09-02)로 지우기 전의 `SequenceInformationExtractorCUBRIDDatabaseImpl`과 같은 내용입니다. main이 지금 쓰는 방식은 6.6에 없습니다 |
| `CUBRIDDialectResolver`, `CUBRIDDialectSelector` | jar에만 있습니다. 설정 없이 CUBRID를 알아보고, 위의 두 설정 이름을 이 방언으로 연결합니다 |
| `CUBRIDFormatFunction` | jar에만 있습니다. 아래 "main과 다른 점"의 format()에 씁니다 |

옮기지 않은 것:

- HQL의 JSON 함수(main의 `function/json`)와 `generate_series`: Hibernate 7.0에 생긴 기능이라 6.6에는
  없습니다.
- 예약어인 CTE 이름과 열 이름에 따옴표를 붙이는 수정: Hibernate 본체를 고친 것이라 jar로 옮길 수 없습니다.
- `CUBRIDTransactionConcurrencyResolver`(HHH-20881): 6.6에는 상위 클래스가 없습니다.

main과 다른 점(main에는 없고 jar에만 있는 코드):

- `supportsLobValueChangePropagation()`이 `false`를 돌려줍니다. 6.6의 `Dialect`에만 있는 메서드(기본값
  `true`, Hibernate 7에서 없어짐)라 main에는 없습니다. jar는 LOB을 값으로 읽어 오므로 읽어 온 LOB을 그
  자리에서 바꿀 수 없습니다. Hibernate는 이 값을 테스트에서만 읽습니다. `BlobLocatorTest`와
  `ClobLocatorTest`는 LOB을 그 자리에서 바꾸는 단계를 건너뛰고, `LobMergeTest`는 통째로 건너뜁니다. main의
  테스트도 CUBRID를 이렇게 분류해 같은 부분을 건너뜁니다.
- 오류 코드 -4(엔진의 ER_INTERRUPTED, "Has been interrupted.")를 `QueryTimeoutException`으로 바꿉니다. 문장이
  시간 제한에 걸려 끊기면 CUBRID가 이 오류를 냅니다. 바꾸지 않으면 일반 JDBC 예외가 되어, JPA가 트랜잭션
  전체를 롤백 전용으로 만듭니다. main의 방언에는 아직 없고, main에서는 이를 확인하는 `FollowOnLockingTest`가
  모든 DB에서 꺼져 있습니다.
- format()을 `to_char` 대신 `date_format`으로, TIME 값은 `time_format`으로 만듭니다. `to_char`는 요일과 월
  이름 뒤에 공백을 채우고(`Monday   `), DATE 값에 시각 형식을 쓰면 `Invalid format.` 오류를 냅니다. Java
  패턴은 `date_format`의 `%` 지정자로 바꾸고, 시간대 오프셋과 지역은 `%TZH`, `%TZM`, `%TZR`로 바꿉니다. 같은
  변환을 쓰는 trunc()는 잘라 낸 문자열을 `to_datetime` 대신 `str_to_date`로 되읽습니다. 요일 번호 `e`는
  `%w`(일요일이 0)가 되어 Java의 값보다 1 작습니다. main은 format() 테스트 3개를 CUBRID에서 건너뜁니다.

## 빌드

jar는 Hibernate 소스가 아니라 Maven Central의 hibernate-core 6.6.12에 맞춰 컴파일하는 독립 빌드입니다
(`cubrid-dialect/settings.gradle`). 그래서 6.6.12에 없는 API를 쓰면 컴파일할 때 바로 드러납니다. 저장소
루트에서 루트의 Gradle wrapper로 빌드합니다.

```
./gradlew -p cubrid-dialect build                 # jar와, DB 없이 도는 감지 테스트(DialectDetectionTest)
./gradlew -p cubrid-dialect publishToMavenLocal   # 샘플 앱이 쓰도록 로컬 Maven 저장소에 설치
```

jar는 `cubrid-dialect/build/libs/cubrid-hibernate-dialect-66-0.1.0-SNAPSHOT.jar`에 생깁니다.
`-PhibernateVersion=6.6.59.Final`을 붙이면 감지 테스트를 다른 6.6 버전으로 돌립니다.

Hibernate 테스트를 이 jar로 돌리려면 jar를 먼저 만들고 CUBRID 프로필로 실행합니다. 테스트는
`cubrid-dialect/build/libs`의 jar를 씁니다.

```
./docker_db.sh cubrid                             # localhost:33000에 CUBRID를 띄웁니다
./gradlew -p cubrid-dialect jar
./gradlew -Pdb=cubrid -Pmain.jdk.version=17 -Ptest.jdk.version=17 :hibernate-core:test --tests 'org.hibernate.orm.test.lob.*'
cubrid-dialect/samples/run.sh                     # 샘플 앱. publishToMavenLocal이 먼저 필요합니다
```

## main의 수정을 옮기는 법

1. 기준 이후 main에서 바뀐 CUBRID 방언 커밋을 찾습니다. `upstream`은 hibernate/hibernate-orm을 가리키는
   원격입니다. 경로의 `*`는 하위 패키지까지 맞습니다.

   ```
   git log --oneline b4823696cea..upstream/main -- 'hibernate-community-dialects/src/main/java/org/hibernate/community/dialect/*CUBRID*'
   ```

2. 바뀐 내용을 `src/main/java/org/cubrid/hibernate/dialect/`의 같은 클래스에 옮깁니다. 위의 "main과 다른
   점"에 적은 코드는 그대로 둡니다.
3. 6.6.12에 없는 API가 필요하면 옮기지 않고, 위의 "옮기지 않은 것"에 이유와 함께 적습니다.
4. 이 README의 기준 커밋을 바꿉니다.
5. push하면 CI가 Hibernate 테스트와 샘플 앱을 돌리고, 직전 매일 실행과 비교한 결과를 보여 줍니다.

## CI

CUBRID/hibernate-orm 저장소의 GitHub Actions에서 돌며, 워크플로는 이 브랜치의
`.github/workflows/cubrid-ci.yml`("CUBRID CI")입니다.

### 언제 무엇을 돌리나

| 실행 | 시작 | Hibernate 테스트 | 샘플 앱 | 비교 대상 | 결과 |
|---|---|---|---|---|---|
| 매일 | 매일 18:30 UTC(한국 03:30) | 전부 | 돌리지 않음 | 직전 매일 실행 | 이슈(레이블 `ci-report-6.6`)와 실행 요약 |
| push | 이 브랜치에 push할 때마다 | 전부 | 돌림 | 직전 매일 실행 | 실행 요약 |
| 수동 | Actions 탭의 Run workflow | `gradle-args`로 정한 범위 | 돌림 | 직전 매일 실행 | 실행 요약 |

GitHub는 예약 실행을 기본 브랜치(main)에서만 하므로, 매일 실행은 main의 "CUBRID CI schedule for Hibernate
6.6"(`.github/workflows/cubrid-ci-6.6.yml`)이 이 브랜치의 CUBRID CI를 `daily=true`로 시작하는 방식입니다.
main 자신의 CUBRID CI도 같은 시각에 돌기 때문에, 둘은 보통 같은 개발 빌드를 시험합니다.

### 시험하는 조합

| CUBRID | 이미지 | JDBC 드라이버 |
|---|---|---|
| 10.2, 11.2, 11.3, 11.4 | Docker Hub의 `cubrid/cubrid:<버전>` | Maven Central의 배포판 11.3.2.0053 |
| Nightly | `ghcr.io/srltas/cubrid-nightly:latest`(develop 개발 빌드) | 이미지 안의 드라이버 |

- Nightly는 엔진과 함께 바뀌는 드라이버를 시험하려고 이미지 안의 드라이버를 씁니다. 게다가 2026-12-16에
  develop에 들어간 internal LOB(CUBRID/cubrid#8884) 뒤로 개발 빌드는 PROTOCOL_V13보다 오래된 드라이버의 접속을
  거부하므로, 배포판 11.3.2.0053으로는 접속할 수 없습니다.
- JDK는 Temurin 17입니다.
- Hibernate 테스트는 기본값 `check -x checkstyleMain`으로 모든 모듈의 테스트를 CUBRID 프로필(`-Pdb=cubrid`)로
  돌립니다. 방언은 이 jar의 `org.cubrid.hibernate.dialect.CUBRIDDialect`입니다(`gradle/databases.gradle`).
  한 모듈이 실패해도 나머지 모듈을 계속 돌리며(`--continue`), 버전마다 30분 안팎 걸립니다.
- 샘플 앱(`samples/run.sh`)은 사용자가 쓰는 방식으로 jar를 넣고, 이 방언이 실제로 쓰이는지와 저장한 값이
  그대로 읽히는지, 페이지 조회, 일괄 수정과 삭제, 중복 키 예외, 행 잠금을 확인합니다.
  - Spring Boot 3.5.6, 방언 설정 없음: Hibernate 6.6.29(Spring Boot 기본), 6.6.12, 6.6.53, 6.6.58, 6.6.59
  - Spring Boot 3.5.6, Hibernate 5 방언 설정
  - Spring Boot 3.5.6, `hibernate-community-dialects`도 함께 있을 때
  - eGovFrame 5.0.2의 라이브러리 구성(Spring 6.2.11, Spring Data JPA 3.5.3, Hibernate 6.6.12): 방언 설정
    없음, eGovFrame 4의 방언 설정
  - 비교용으로 6.6에 들어 있는 원래 방언. 결과에 세지 않습니다.

### 결과 보는 법

- 매일 실행은 Issues에 `CUBRID CI (Hibernate 6.6) <한국 날짜>: <요약>` 제목으로 올라옵니다. 새 실패가 있거나
  어떤 버전의 결과가 빠졌으면 이슈가 열린 채로 남고, 아니면 바로 닫힙니다.
- 실행마다 Summary 탭에 Report Summary가 나옵니다. 버전별 표(테스트, 건너뜀, 실패, 새 실패, 고쳐짐),
  What changed(직전 매일 실행과 달라진 엔진 빌드, 드라이버, 커밋), New failures, Fixed, Coverage(건너뛴
  테스트와 테스트 수의 변화), Still failing(계속 실패하는 테스트와 실패가 시작된 날) 순서입니다.
- 실패 0이 목표가 아닙니다. CUBRID가 지원하지 않는 기능을 쓰는 테스트, Hibernate 6.6 본체의 결함으로
  실패하는 테스트가 원래 있습니다. 볼 것은 직전 매일 실행과 달라진 부분입니다.
- 매일 실행만 다음 비교의 기준이 됩니다. push나 수동 실행은 매일 비교에 끼어들지 않습니다.
- Artifacts: `test-results-<버전>`(JUnit XML), `cubrid-results-<버전>`(버전별 요약, 30일 보관), 매일
  실행의 `cubrid-report-state`(다음 비교의 기준, 90일), 그 밖의 실행의 `cubrid-report`(90일).

### 직접 돌리기

Actions 탭에서 CUBRID CI를 고르고 Run workflow를 누른 뒤, 브랜치는 `6.6.12-cubrid`를 고릅니다.

- `gradle-args`: 돌릴 Gradle 작업과 필터입니다. 기본값 `check -x checkstyleMain`은 전부를 돌립니다. 값은
  공백으로만 나뉘고 따옴표는 글자 그대로 Gradle에 넘어가므로, 따옴표 없이 씁니다.
- `daily`: 보통은 끕니다. 켜면 그 실행이 다음 비교의 기준이 되고 이슈가 올라갑니다.

```
gh workflow run cubrid-ci.yml -R CUBRID/hibernate-orm --ref 6.6.12-cubrid \
  -f gradle-args=':hibernate-core:test --tests org.hibernate.orm.test.lob.*'
```

### 바꿀 때

- CUBRID 버전을 더하거나 뺄 때: `cubrid-ci.yml`의 test와 samples 두 matrix, 그리고 report 작업의 `EXPECT`를
  함께 고칩니다. `EXPECT`에 있는 버전의 결과가 없으면 그 실행은 incomplete로 표시되고 이슈가 열린 채 남습니다.
- 배포판 드라이버 버전: 루트 `settings.gradle`의 `version "cubrid", ...`와 두 샘플 pom의
  `cubrid-jdbc.version`을 함께 바꿉니다.
- 매일 실행의 시각과 대상 브랜치: main의 `.github/workflows/cubrid-ci-6.6.yml`(cron과 `BRANCH`)입니다.
- Hibernate 기준 버전을 바꿀 때(예: eGovFrame 5.1 정식이 6.6.58로 나올 때): 새 태그에서 브랜치를 만들어 이
  브랜치의 커밋을 옮기고, main의 `BRANCH`를 바꿉니다. 위 표의 첫 세 줄(미러, 빌드 캐시 서버, 컨테이너 도구)은
  6.6.12에 없어서 뒤 버전에서 가져온 것이므로, 새 태그에 이미 들어 있는 것은 옮기지 않습니다.

## 출처와 라이선스

방언 클래스는 Hibernate main의 `hibernate-community-dialects`(Apache License 2.0)에서 가져왔고, jar의 pom에도
(`build.gradle`) Apache-2.0으로 적었습니다. Hibernate 6.6 자체는 LGPL 2.1입니다. 배포하려면 그 전에 배포 여부, 좌표, 올릴
저장소를 정하고, 라이선스 파일과 바꾼 파일에 대한 고지를 더해야 합니다.
