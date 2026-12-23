# Hibernate ORM 6.6용 CUBRID 방언 jar (개념 검증)

Hibernate ORM 6.6에서 쓰는 CUBRID 방언을 별도 jar로 만든 것입니다. eGovFrame 5와 Spring Boot 3.5는
Hibernate 6.6을 쓰는데, 6.6에 들어 있는 CUBRID 방언(`org.hibernate.community.dialect.CUBRIDDialect`)에는
CUBRID가 Hibernate main(8.1)에 넣은 수정이 하나도 없습니다. 이 jar는 main의 방언을 6.6의 API에 맞게 옮긴
것입니다.

지금은 개념 검증 단계입니다. 좌표(groupId, artifactId), 패키지 이름, 버전은 임시 값이고, 어디에도 배포하지
않았습니다.

## 이 브랜치

`6.6.12-cubrid`는 Hibernate 6.6.12 태그에 CUBRID용 커밋을 얹은 브랜치입니다. 6.6.12는 eGovFrame 5.0.x(최신
정식 5.0.2)가 쓰는 버전입니다. eGovFrame 5.1.0-Beta-2는 6.6.58을 씁니다. Hibernate 본체는 6.6.12 그대로이고,
테스트는 CUBRID가 할 수 없는 기능을 쓰는 것만 건너뛰거나 main처럼 고쳤습니다(아래 "테스트에서 바꾼 것"). 그래서
테스트 결과가 바뀌면 원인은 CUBRID 엔진, JDBC 드라이버, 이 jar 중 하나입니다.

| 커밋 내용 | 파일 |
|---|---|
| Maven Central 미러. 2026-12-16에 Maven Central이 GitHub 러너에 429(요청 과다)를 돌려줘 빌드가 멈춘 일이 있어서, 6.6.59의 미러 설정과 업스트림이 2026-12-15, 2026-12-16에 6.6 브랜치에 넣은 수정 2건을 가져왔습니다 | `gradle/init.gradle`, `settings.gradle`, `gradle/java-module.gradle`, `tooling/hibernate-gradle-plugin/` |
| 빌드 캐시 서버. 6.6.12가 쓰는 `ge.hibernate.org`는 지금 hibernate.org 홈페이지로 넘어가서, 빌드가 캐시 대신 HTML을 받아 실패합니다. 업스트림이 새 서버(`develocity.commonhaus.dev`)로 바꾼 커밋을 가져왔습니다 | `gradle/gradle-develocity.gradle`, `README.adoc` |
| 컨테이너 도구. 6.6.12의 `docker_db.sh`는 podman이 있으면 podman을 먼저 씁니다. GitHub 러너에는 둘 다 있어서 CI의 `docker` 명령이 컨테이너를 찾지 못하므로, 업스트림이 docker를 먼저 쓰도록 바꾼 커밋을 가져왔습니다 | `docker_db.sh` |
| CUBRID DB 프로필, 컨테이너, 드라이버 | `gradle/databases.gradle`, `docker_db.sh`, `settings.gradle`, `gradle/java-module.gradle` |
| 테스트용 연결 풀: 테스트가 기본 시간대를 바꾸면 연결을 새로 엽니다. 그대로 두면 이전 시간대로 연 연결 때문에 날짜, 시간 테스트가 무더기로 실패합니다 | `hibernate-testing/.../SharedDriverManagerConnectionProviderImpl.java` |
| 테스트의 gate와 skip, main에서 옮긴 테스트 수정(아래 "테스트에서 바꾼 것") | `hibernate-testing/`, `hibernate-core/src/test/` |
| jar와 샘플 앱 | `cubrid-dialect/` |
| CI | `.github/workflows/cubrid-ci.yml`, `.github/cubrid-ci/` |

커밋 목록은 `git log --oneline 6.6.12..6.6.12-cubrid`로 볼 수 있습니다.

## 빌드

jar는 Hibernate 소스가 아니라 Maven Central의 hibernate-core 6.6.12에 맞춰 컴파일하는 독립 빌드입니다
(`cubrid-dialect/settings.gradle`). 그래서 6.6.12에 없는 API를 쓰면 컴파일할 때 바로 드러납니다. 저장소
루트에서 루트의 Gradle wrapper(Gradle 8.8)로 빌드합니다. JDK는 CI와 같은 17을 쓰므로, 기본 JDK가 다르면
`JAVA_HOME`이 JDK 17을 가리키게 하고 실행합니다. 처음 빌드할 때 Maven Central에서 hibernate-core 6.6.12와
JUnit을 받습니다.

```
./gradlew -p cubrid-dialect build                 # jar와, DB 없이 도는 감지 테스트(DialectDetectionTest)
./gradlew -p cubrid-dialect publishToMavenLocal   # 로컬 Maven 저장소에 설치
```

- jar는 `cubrid-dialect/build/libs/cubrid-hibernate-dialect-66-0.1.0-SNAPSHOT.jar`에 생깁니다. 방언 클래스와,
  Hibernate가 이 방언을 찾게 하는 `META-INF/services`의 등록 두 개(`DialectResolver`, `DialectSelector`)가
  들어 있습니다. 다른 라이브러리는 담지 않고 pom에도 의존성이 없으므로, hibernate-core는 애플리케이션에 있는
  것을 씁니다.
- `publishToMavenLocal`은 jar와 pom을 `~/.m2/repository/org/cubrid/cubrid-hibernate-dialect-66/0.1.0-SNAPSHOT/`에
  넣습니다. 같은 PC의 Maven 프로젝트와 샘플 앱은 여기서 jar를 가져갑니다.
- `-PhibernateVersion=6.6.59.Final`을 붙이면 감지 테스트를 다른 6.6 버전으로 돌립니다.

### 이 jar로 Hibernate 테스트와 샘플 앱 돌리기

Hibernate 테스트를 이 jar로 돌리려면 jar를 먼저 만들고 CUBRID 프로필로 실행합니다. 테스트는
`cubrid-dialect/build/libs`의 jar를 씁니다.

```
./docker_db.sh cubrid                             # localhost:33000에 CUBRID를 띄웁니다
./gradlew -p cubrid-dialect jar
./gradlew -Pdb=cubrid -Pmain.jdk.version=17 -Ptest.jdk.version=17 :hibernate-core:test --tests 'org.hibernate.orm.test.lob.*'
cubrid-dialect/samples/run.sh                     # 샘플 앱. publishToMavenLocal이 먼저 필요합니다
```

## 쓰는 법

jar 하나로 Hibernate 6.6.12 이후의 6.6, CUBRID 10.2 이상, Java 17 이상을 지원합니다. Hibernate 7로 올릴 때는
이 jar를 뺍니다.

### 애플리케이션에 넣기

아직 어느 저장소에도 올리지 않았으므로, 빌드한 jar를 Maven 저장소에 넣고 CUBRID JDBC 드라이버와 함께
의존성으로 씁니다. jar를 빌드한 PC에서는 `publishToMavenLocal`이 로컬 Maven 저장소에 넣어 줍니다. jar 파일만
받았다면 아래처럼 로컬 Maven 저장소에 설치하고, 사내 Maven 저장소에 올릴 때도 같은 좌표를 씁니다.

```
mvn install:install-file -Dfile=cubrid-hibernate-dialect-66-0.1.0-SNAPSHOT.jar \
  -DgroupId=org.cubrid -DartifactId=cubrid-hibernate-dialect-66 -Dversion=0.1.0-SNAPSHOT -Dpackaging=jar
```

```xml
<dependency>
	<groupId>org.cubrid</groupId>
	<artifactId>cubrid-hibernate-dialect-66</artifactId>
	<version>0.1.0-SNAPSHOT</version>
	<scope>runtime</scope>
</dependency>
```

Gradle에서는 `repositories`에 `mavenLocal()`을 더하고
`runtimeOnly 'org.cubrid:cubrid-hibernate-dialect-66:0.1.0-SNAPSHOT'`을 씁니다.

`hibernate-community-dialects`는 필요 없습니다. 두 jar가 함께 있으면 어느 방언이 쓰일지가 클래스 경로 순서에
달려 있으므로, 그때는 `org.cubrid.hibernate.dialect.CUBRIDDialect`를 직접 지정합니다.

### 설정

Hibernate가 CUBRID에 연결할 때 이 방언을 스스로 고르므로 `hibernate.dialect`는 설정하지 않아도 됩니다.
설정에 `CUBRID`나 Hibernate 5 시절 이름 `org.hibernate.dialect.CUBRIDDialect`(eGovFrame 4의 설정)가 남아
있어도 이 방언이 쓰입니다.

- Spring Boot: URL만으로는 CUBRID 드라이버를 알아내지 못하므로
  `spring.datasource.driver-class-name=cubrid.jdbc.driver.CUBRIDDriver`를 꼭 적습니다. 예:
  `samples/spring-boot/src/main/resources/application.properties`
- eGovFrame 5: `HibernateJpaVendorAdapter`의 `databasePlatform`에 방언을 적는 구성이면, 그 값을 비워 두거나
  eGovFrame 4에서 쓰던 `org.hibernate.dialect.CUBRIDDialect`를 그대로 둡니다. 예:
  `samples/egovframe5/src/main/java/org/cubrid/sample/JpaConfiguration.java`

어느 방언이 쓰였는지 보려면 로거 `org.hibernate.orm.dialect`를 DEBUG로 둡니다(Spring Boot에서는
`logging.level.org.hibernate.orm.dialect=debug`). 로그의 `Using dialect:` 뒤에
`org.cubrid.hibernate.dialect.CUBRIDDialect`가 나오면 이 jar의 방언입니다.

### JDBC 드라이버

- CUBRID 10.2부터 11.4까지: Maven Central의 `org.cubrid:cubrid-jdbc` 배포판(지금 최신은 11.3.2.0053)을
  씁니다. 이 배포판에는 아래 "알려진 제약"의 드라이버 결함이 있습니다.
- CUBRID develop(Nightly): 2026-12-16에 develop에 들어간 internal LOB(CUBRID/cubrid#8884) 뒤로 개발 빌드는
  PROTOCOL_V13보다 오래된 드라이버의 접속을 거부하므로, 엔진에 들어 있는 드라이버
  (`$CUBRID/jdbc/cubrid_jdbc.jar`)를 씁니다.

## 알려진 제약

이 jar를 써도 남는 문제입니다. 2026-12-23(한국 시각)의 매일 실행에서 Hibernate 테스트는 10.2, 11.2, 11.3,
11.4에서 50개씩, Nightly에서 13개가 실패했고, 원인은 아래 셋 중 하나입니다. 고칠 곳이 jar 밖에 있어서
테스트를 건너뛰지 않고 실패로 남겨 둡니다.

| 원인 | 10.2부터 11.4까지 | Nightly | 없어지는 때 |
|---|---|---|---|
| JDBC 드라이버 | 42 | 0 | 고친 드라이버가 배포되어 이 브랜치의 드라이버 버전을 올릴 때(아래 "바꿀 때") |
| CAS | 0 | 5 | CBRD-27984가 고쳐질 때. 10.2부터 11.4까지는 그 버전들에도 수정이 들어가야 합니다 |
| Hibernate 6.6 본체 | 8 | 8 | 정하지 않음 |

### JDBC 드라이버의 결함

배포판 11.3.2.0053의 결함입니다. 모두 cubrid-jdbc의 develop에서 고쳐져 develop 드라이버를 쓰는 Nightly에서는
통과하지만, 고친 드라이버는 아직 배포되지 않았습니다.

| 겪는 일 | 조건 | 이슈 | 실패하는 테스트 |
|---|---|---|---|
| `hibernate.jdbc.time_zone`을 설정해도 DB에는 JVM 기본 시간대의 시각이 들어갑니다. 그래서 `hibernate.jdbc.time_zone=UTC`로도 일광 절약 시간이 끝나 겹치는 한 시간의 시각이 1시간 어긋나고, 1900년 이전의 일부 `Instant`는 50분에서 1시간 어긋납니다 | 드라이버가 `setTimestamp`, `getTimestamp` 같은 메서드의 Calendar 인자를 무시하고 JVM 기본 시간대로 바꿉니다. Hibernate는 `Instant`를 늘 UTC Calendar로 넘기므로, 1900년 이전 `Instant`는 시간대를 설정하지 않아도 어긋납니다(테스트에서는 JVM 기본 시간대가 Europe/Paris, Europe/Amsterdam일 때 1899-12-31T23:59:59.999999999Z) | APIS-1120 | `InstantTest` 12개, `OffsetDateTimeTest` 2개, `ZonedDateTimeTest` 2개, `JdbcTimeCustomTimeZoneTest`, `JdbcTimestampCustomTimeZoneTest`, `JdbcTimestampCustomSessionLevelTimeZoneTest` |
| java.time 값을 쓰거나 읽을 때 `IllegalArgumentException`이나 `UnsupportedOperationException`이 납니다 | `hibernate.type.java_time_use_direct_jdbc=true`(기본값 false)이거나, `@JdbcTypeCode(SqlTypes.LOCAL_DATE_TIME)`처럼 java.time 값을 드라이버에 그대로 넘기는 JDBC 타입을 지정했을 때 | APIS-1107 | `JavaTimeJdbcTypeTests` 4개, `GlobalJavaTimeJdbcTypeTests` 4개, `JavaTimeFractionalSecondsTests` 2개 |
| 길이 0인 바이트 값을 저장하면 `Type conversion error`가 납니다 | 빈 `byte[]`, 빈 `Blob`, 바이트로 바꿔 저장하는 빈 배열 | APIS-1121 | `ImageTest` 2개, `MaterializedBlobTest` 2개, `UUIDTypeConverterTest` 2개, `BlobLocatorTest`, `EnumArrayTest` |
| BLOB 열의 값과, XML로 매핑해 CLOB 열에 저장한 값이 예외 없이 null로 읽힙니다 | 같은 행에서 앞서 읽은 열이 NULL일 때. 드라이버가 LOB 열을 `getBytes`, `getString`으로 읽고 나서 `wasNull()`을 갱신하지 않습니다 | APIS-1122 | `XmlMappingTests$Jackson` 2개, `VersionedLobTest`, `BasicHibernateAnnotationsTest#testSerialized` |
| `Connection.setNetworkTimeout()`이 구현되어 있지 않습니다 | 테스트 도구가 잠금을 기다리는 쿼리를 이것으로 끊습니다 | APIS-1123 | `LockTest#testContendedPessimisticLock` |

### CAS의 결함

길이 0인 `bit varying` 바인드 값을 CAS가 NULL로 저장합니다(CBRD-27984). Hibernate는 배열 타입이 없는 DB에서
배열을 바이트로 바꿔 `bit varying` 열에 저장하므로, 빈 배열이 null로 읽힙니다. Nightly에서는 `EnumArrayTest`
5개가 이것으로 실패합니다. 10.2부터 11.4까지는 드라이버가 길이 0인 바이트 값을 먼저 거부해서(APIS-1121) 가려져
있을 뿐이라, 드라이버를 올리면 그 버전들에서도 실패합니다.

### Hibernate 6.6 본체의 결함

모든 버전에서 같은 8개가 실패합니다. main에서는 고쳐졌거나 고치는 PR이 있지만 6.6에는 들어가지 않았습니다.
2026-12-23에 jar에서 우회하지 않고 우선순위를 미뤄 두기로 했습니다.

| 겪는 일 | 조건 | main | 실패하는 테스트 |
|---|---|---|---|
| CTE를 쓴 쿼리가 SQL 문법 오류를 냅니다 | CTE 이름이나 열 이름이 CUBRID 예약어일 때(예: `data`, `depth`). 6.6은 이 이름들을 따옴표로 감싸지 않습니다. 재귀 CTE에 `search breadth first`를 쓰면 Hibernate가 `depth` 열을 만들어 넣으므로 늘 실패합니다 | CTE 이름은 HHH-20650에서 고쳐졌고, 열 이름과 `depth` 열은 HHH-21088(PR #13874)에서 고치는 중입니다 | `HQLTest` 2개, `CteTests#testRecursiveSearchClause` |
| FROM 절에 서브쿼리를 쓴 쿼리가 SQL 문법 오류를 냅니다 | 서브쿼리의 열 별칭이 CUBRID 예약어일 때(예: `data`). 6.6은 이 별칭을 따옴표 없이 파생 테이블의 열 이름으로 씁니다 | 통과 | `InSubqueryPredicateAnonymousTupleTest` 2개 |
| 스키마 검증이 있는 테이블을 없다고 봅니다 | `hibernate.hbm2ddl.jdbc_metadata_extraction_strategy=individually`(기본값 `grouped`)이고 테이블 이름을 따옴표로 감쌌을 때(테스트는 `hibernate.temp.use_jdbc_metadata_defaults=false`도 씁니다) | HHH-21091에서 고쳐짐 | `SchemaUpdateWithUseJdbcMetadataDefaultsSettingToFalseAndQuotedNameTest` |
| Envers로 감사하는 엔티티를 저장하지 못합니다 | 스트림으로 만든 `Blob`(`BlobProxy.generateProxy(InputStream, long)`)을 저장할 때. `byte[]`로 만든 `Blob`은 됩니다 | HHH-18806에서 고쳐짐 | envers의 `BasicBlobTest#testGenerateProxyStream` 2개 |

## 담긴 것과 뺀 것

Hibernate main의 `f49c9820225`(2026-12-21)를 기준으로 옮겼습니다. 6.6의 CUBRID 클래스는 쓰지 않았습니다.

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
- 예약어인 CTE 이름과 열 이름에 따옴표를 붙이는 수정: Hibernate 본체를 고친 것이라 그대로는 옮길 수
  없습니다(위의 "Hibernate 6.6 본체의 결함").
- `CUBRIDTransactionConcurrencyResolver`(HHH-20881): 6.6에는 상위 클래스가 없습니다.
- `CUBRIDAggregateSupport`가 열의 쓰기 식 대신 `?`를 넘기게 한 변경(HHH-21491, 2026-12-17): main은 같은
  변경에서 쓰기 식을 SQL AST로 옮기고 `SelectableMapping.getWriteExpression()`을 없앴습니다. 6.6에는 그 변경이
  없으므로 지금처럼 쓰기 식을 넘겨야 합니다.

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

## main의 수정을 옮기는 법

1. 기준 이후 main에서 바뀐 CUBRID 방언 커밋을 찾습니다. `upstream`은 hibernate/hibernate-orm을 가리키는
   원격입니다. 경로의 `*`는 하위 패키지까지 맞습니다.

   ```
   git log --oneline f49c9820225..upstream/main -- 'hibernate-community-dialects/src/main/java/org/hibernate/community/dialect/*CUBRID*'
   ```

2. 바뀐 내용을 `src/main/java/org/cubrid/hibernate/dialect/`의 같은 클래스에 옮깁니다. 위의 "main과 다른
   점"에 적은 코드는 그대로 둡니다.
3. 6.6.12에 없는 API가 필요하면 옮기지 않고, 위의 "옮기지 않은 것"에 이유와 함께 적습니다.
4. 이 README의 기준 커밋을 바꿉니다.
5. push하면 CI가 Hibernate 테스트와 샘플 앱을 돌리고, 직전 매일 실행과 비교한 결과를 보여 줍니다.

## 테스트에서 바꾼 것

CUBRID가 할 수 없는 기능을 쓰는 테스트와, 다른 DB의 동작이나 SQL 문장을 기대하는 테스트는 건너뜁니다. 이유는
그 테스트가 6.6.12에서 낸 실패 메시지로 확인했습니다. main이 같은 테스트를 고쳤으면 건너뛰지 않고 그 수정을
옮겼습니다. JDBC 드라이버의 결함, Hibernate 6.6 본체의 결함, `EnumArrayTest`(CAS의 결함)는 고칠 곳이 따로
있으므로 건너뛰지 않고 실패로 남깁니다(위의 "알려진 제약").

### 방언을 알아보는 법

6.6.12의 테스트 도구는 방언을 클래스로 가립니다. CI가 쓰는 이 jar의 `org.cubrid.hibernate.dialect.CUBRIDDialect`는
6.6의 `CUBRIDDialect`를 상속하지 않으므로, 그대로는 CUBRID용 skip이 이 방언에 맞지 않습니다. 그래서
`hibernate-testing`을 고쳤습니다.

- `DialectFeatureChecks.isCUBRID()`: 6.6의 방언과 이 jar의 방언을 모두 CUBRID로 봅니다. 아래 gate는 모두 이것으로
  판단합니다.
- `@SkipForDialect(dialectClass = CUBRIDDialect.class)`가 이 jar의 방언에도 맞습니다. JUnit 5는
  `DialectFilterExtension`, JUnit 4는 `CustomRunner`가 처리합니다.

6.6.12의 테스트에는 원래 CUBRID용 skip이 없으므로, 이 변경은 아래 표의 테스트에만 영향을 줍니다.

### 건너뛰는 테스트

기능 gate(`@RequiresDialectFeature`)를 먼저 쓰고, 기능으로 묶기 어려운 것만 skip(`@SkipForDialect`)을 씁니다.
gate는 JUnit 5용이 `DialectFeatureChecks`, JUnit 4용이 `DialectChecks`에 있습니다.

| 이유 | 처리 | 테스트 |
|---|---|---|
| FULL OUTER JOIN이 없음 | gate `SupportsFullJoin`(6.6.12에 있던 gate에 CUBRID를 더함) | 이 gate가 붙은 14개 |
| 괄호로 묶은 조인을 조인의 오른쪽에 둘 수 없음 | gate `SupportsNestedJoinGroups` | `WithClauseTest` 4개, `where` 패키지의 `EagerToManyWhere*` 7개 등 24개 |
| 조인 조건(ON)에 서브쿼리를 쓸 수 없음 | skip | `OuterJoinTest` 3개, `CorrelatedListJoinInSubqueryTest`, `JoinSubqueryTest`, `InferenceTest` 각 1개 |
| 윈도 함수에 ROWS, RANGE 프레임 절이 없음 | gate `SupportsWindowFrames` | `CriteriaWindowFunctionTest` 2개, `WindowFunctionTest` 1개 |
| JDBC escape(`{fn ...}`)를 처리하지 않음 | gate `SupportsJdbcEscapes` | `ManyToOneWithFormulaTest`, `FormulaFromHbmTests`, `CompositeElementTest` 각 1개 |
| datetime의 소수 초는 늘 밀리초 3자리(0자리로 줄이거나 6자리 이상으로 늘릴 수 없음) | gate `SupportsTimestampPrecision0`, `SupportsMicroSecondPrecision` | `FractionalSecondsTests`, `JavaTimeFractionalSecondsTests`의 `testUsage0`, `testUsage9` |
| `CURRENT_TIMESTAMP`가 초 단위 | skip(클래스) | `MultipleGeneratedValuesTests`, `ProposedGeneratedTests` |
| 배열 타입이 없어 JSON에 담긴 배열을 다루지 못함 | gate `SupportsStructuralArrays` | `JsonWithArrayEmbeddableTest` 6개 |
| 생성 열(generated column)이 없음 | skip(클래스) | `GeneratedAlwaysTest` |
| boolean 타입이 없고 tinyint는 smallint와 같으며, numeric과 decimal의 정밀도는 38까지 | skip | `NativeQueryResultTypeAutoDiscoveryTest` 5개 |
| CUBRID에 `datediff`가 따로 있어 `datediff(unit, x, y)` 형태를 쓸 수 없음 | skip | `FunctionTests#testDateAddDiffFunctions` |
| varchar를 bit varying으로 cast할 수 없음(행이 있을 때만 오류가 나므로 빈 테이블에서는 통과) | skip | `FunctionTests#testCastBinaryWithLength` |
| UUID 타입이 없어 방언이 varchar로 저장하므로, 그 열을 바이트로 읽으면 타입 변환 오류 | skip | `FunctionTests#testUUIDColumnFunction` |
| 방언이 `listagg`를 등록하지 않음 | gate `SupportsListagg` | `HQLTest` 1개 |
| `zone`이 CUBRID 예약어라 `Template`이 열 이름으로 보지 않음 | skip | `TemplateTest#templateLiterals` |
| 방언이 예약어 이름을 따옴표로 감싸므로, 예약어 이름으로 일부러 실패시키는 DDL이 성공함 | gate `NoAutoQuotingEnabled` | `SchemaMigratorHaltOnErrorTest`, `SchemaUpdateHaltOnErrorTest` |
| blob 열에 NOT NULL을 걸 수 없음 | skip | `InterfaceProxyTest` |
| boolean 매개변수를 문자열 열과 정수 열에 오류 없이 바꿔 넣음(테스트는 오류를 기대) | skip | `FilterParameterTests` 2개 |
| 11.5 전에는 외래 키를 검사할 때 참조하는 행에 공유 잠금을 걸려 해서, 그 행을 배타 잠금으로 잡은 다른 트랜잭션을 기다리다 시간 초과 | gate `SupportsForeignKeyCheckOnLockedRow`(11.5 전에만) | `LockTest` 2개 |
| 10.2에서만: `count()`의 결과가 int(11.2부터 bigint) | skip(`majorVersion = 10`) | `NativeQueryResultBuilderTests#fullyImplicitTest2` |
| 10.2에서만: `member of treat(...)`가 만드는 외부 조인을 최적화하지 못함 | skip(`majorVersion = 10`) | `TreatKeywordTest#memberOfTreatTest` |

### main에서 옮긴 테스트 수정

| 테스트 | 수정 | main |
|---|---|---|
| `BulkManipulationTest`(`legacy/Multi.hbm.xml`) | 테이블 이름 `rootclass`가 CUBRID 시스템 테이블 이름과 같아 만들 수 없으므로 `root_class`로 바꿈 | HHH-20885 |
| `IdBagSequenceTest` | CUBRID는 `create serial`을 쓰므로, 기대하는 문장을 방언의 시퀀스 생성 문장에서 만듦 | HHH-20885 |
| `TypeOverrideTest` | CUBRID 방언이 쓰는 BLOB 타입(`MATERIALIZED`)을 기대값에 더함 | HHH-20885 |
| `NativeQueryResultBuilderTests#testNativeQueryWithResultClass` | `data`가 CUBRID 예약어라 네이티브 SQL의 열을 별칭으로 한정함(`be.data`) | HHH-20885 |
| `OverrideStandardJavaTypeTest` | `language`가 CUBRID 예약어라 네이티브 SQL의 열 이름을 방언으로 따옴표 처리함 | HHH-19506 |
| `InsertOrderingSelfReferenceTest`, `JoinedSubclassWithExplicitDiscriminatorTest` | 구분 열 이름이 예약어 `type`이라 방언이 따옴표로 감싸서 기대한 SQL이나 이름과 달라지므로, 예약어가 아닌 이름으로 바꿈 | HHH-20538 |
| `InsertOrderingSelfReferenceTest`(`BaseInsertOrderingTest`) | 방언이 `"Parameter"`, `"parent_id"`처럼 따옴표로 감싼 SQL을 만들므로, 기대하는 SQL을 여러 형태로 받게 함 | HHH-19506 |
| `AttributeJoinWithJoinedInheritanceTest#testLeftJoinSelectFk` | 순서를 정하지 않은 쿼리의 결과 순서를 확인하므로 `order by r.id`를 더함(11.2에서 순서가 바뀌어 실패) | HHH-20250 |
| 모든 테스트(`hibernate.properties`) | CUBRID에는 임시 테이블이 없어 HQL의 다중 테이블 update, delete, insert가 쓰는 `HTE_` 테이블을 일반 테이블로 만듦. 테스트 도구 밖에서 SessionFactory를 만드는 클래스는 이 테이블을 지우지 않아서, 이름이 같고 열이 다른 테이블을 쓰는 다음 클래스가 실패함(`AccessMappingTest`가 남긴 `HTE_Animal` 때문에 `BulkManipulationTest#testInsertWithManyToOne` 실패). SessionFactory를 닫을 때 지우도록 `hibernate.query.mutation_strategy.persistent.drop_tables=true`를 더함 | HHH-18967 |
| `JavaTimeJdbcTypeTests`, `GlobalJavaTimeJdbcTypeTests`의 `testLocalTime` | time에 소수 초가 없으므로 시작 값을 초 단위로 맞춤 | HHH-17576 |
| `JsonEmbeddableTest`, `NestedJsonEmbeddableTest`(`EmbeddableAggregate`) | CUBRID는 밀리초까지 저장하므로 테스트 값의 소수 초를 1마이크로초에서 3밀리초로 바꿈 | HHH-18801 |
| `MergeRecordEmbeddedIdTest`, `RecordIdClassTest` | 서로 참조하는 행을 `delete` 한 문장으로 지우면 CUBRID는 행마다 외래 키를 검사해 실패하므로, 정리를 truncate로 바꿈 | `19893b89d76` |

### main과 다르게 한 것

- 조인 조건의 서브쿼리와 `CURRENT_TIMESTAMP`: main은 gate(`SupportsSubqueryInOnClause`,
  `CurrentTimestampHasMicrosecondPrecision`)로 건너뜁니다. 6.6.12에서는 같은 gate를 단 테스트 가운데 CUBRID에서
  통과하는 것이 44개 있어서, gate는 그대로 두고 실패하는 테스트에만 skip을 달았습니다.
- `JsonWithArrayEmbeddableTest`, `CompositeElementTest`, `FormulaFromHbmTests`: main은 클래스 전체를 건너뛰지만,
  6.6.12에서는 통과하는 메서드가 있어서 실패하는 메서드에만 달았습니다.
- `LockTest`의 두 테스트: main은 모든 버전에서 건너뛰지만, Nightly(11.5)에서는 통과하므로 11.5 전에만 건너뜁니다.
- 10.2에서만 건너뛰는 두 테스트: main은 `VersionMatchMode`로 버전 범위를 정하지만 6.6.12에는 없어서, 주 버전만
  보는 `majorVersion = 10`으로 가립니다.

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

- Nightly는 엔진과 함께 바뀌는 드라이버를 시험하려고 이미지 안의 드라이버를 씁니다. 배포판 11.3.2.0053으로는
  개발 빌드에 접속할 수도 없습니다(위의 "JDBC 드라이버").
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
- 실패 0이 목표가 아닙니다. CUBRID가 지원하지 않는 기능을 쓰는 테스트는 건너뛰지만("테스트에서 바꾼 것"),
  JDBC 드라이버의 결함과 Hibernate 6.6 본체의 결함으로 실패하는 테스트는 고칠 곳이 따로 있어서 실패로 남겨
  둡니다. 볼 것은 직전 매일 실행과 달라진 부분입니다. 지금 남은 실패와 그 원인은 위의 "알려진 제약"에 있습니다.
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
  `cubrid-jdbc.version`을 함께 바꿉니다. "알려진 제약"의 드라이버 결함을 고친 배포판이 나오면 이렇게 올리고,
  다음 매일 실행의 결과로 "알려진 제약"을 고칩니다.
- 매일 실행의 시각과 대상 브랜치: main의 `.github/workflows/cubrid-ci-6.6.yml`(cron과 `BRANCH`)입니다.
- 테스트를 더 건너뛰거나 되살릴 때: 그 테스트가 낸 실패 메시지로 이유를 확인하고, main이 같은 테스트를 어떻게
  처리했는지 본 뒤 "테스트에서 바꾼 것"의 표를 함께 고칩니다. 드라이버나 Hibernate 본체의 결함은 건너뛰지 않습니다.
- Hibernate 기준 버전을 바꿀 때(예: eGovFrame 5.1 정식이 6.6.58로 나올 때): 새 태그에서 브랜치를 만들어 이
  브랜치의 커밋을 옮기고, main의 `BRANCH`를 바꿉니다. 위 표의 첫 세 줄(미러, 빌드 캐시 서버, 컨테이너 도구)은
  6.6.12에 없어서 뒤 버전에서 가져온 것이므로, 새 태그에 이미 들어 있는 것은 옮기지 않습니다.

## 출처와 라이선스

방언 클래스는 Hibernate main의 `hibernate-community-dialects`(Apache License 2.0)에서 가져왔고, jar의 pom에도
(`build.gradle`) Apache-2.0으로 적었습니다. Hibernate 6.6 자체는 LGPL 2.1입니다. 배포하려면 그 전에 배포 여부, 좌표, 올릴
저장소를 정하고, 라이선스 파일과 바꾼 파일에 대한 고지를 더해야 합니다.
