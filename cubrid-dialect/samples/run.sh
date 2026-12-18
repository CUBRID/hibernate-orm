#!/usr/bin/env bash
# Run the sample applications against the CUBRID on localhost, in the ways a user may set them up.
# The dialect must be in the local Maven repository: ./gradlew -p cubrid-dialect publishToMavenLocal
# CUBRID_JDBC_VERSION, when set, takes the place of the released driver of the poms; that version
# must be in the local Maven repository as well.
# The outcome goes to $GITHUB_STEP_SUMMARY when that is set.
set -uo pipefail
cd "$(dirname "$0")"

summary=${GITHUB_STEP_SUMMARY:-/dev/null}
log=$(mktemp)
failed=0

# usage: run <title> <sample> [maven arguments]
run() {
    local title=$1 sample=$2
    shift 2
    echo "::group::$title"
    mvn -B -ntp -f "$sample/pom.xml" clean test ${CUBRID_JDBC_VERSION:+"-Dcubrid-jdbc.version=$CUBRID_JDBC_VERSION"} "$@" 2>&1 \
        | tee "$log"
    local status=${PIPESTATUS[0]}
    echo "::endgroup::"
    # the last of these lines is the total
    local counts
    counts=$(grep -o 'Tests run: [0-9]*, Failures: [0-9]*, Errors: [0-9]*' "$log" | tail -n 1)
    echo "$title: ${counts:-no tests were run}"
    echo "| $title | ${counts:-no tests were run} |" >> "$summary"
    return "$status"
}

printf '| Application | Result |\n|---|---|\n' >> "$summary"

run "Spring Boot 3.5.6, no dialect setting (Hibernate 6.6.29)" spring-boot || failed=1
for version in 6.6.12 6.6.53 6.6.58 6.6.59; do
    run "Spring Boot 3.5.6, no dialect setting (Hibernate $version)" spring-boot \
        "-Dhibernate.version=$version.Final" || failed=1
done
run "Spring Boot 3.5.6, dialect setting of Hibernate 5" spring-boot \
    -Dspring.jpa.database-platform=org.hibernate.dialect.CUBRIDDialect || failed=1
run "Spring Boot 3.5.6, hibernate-community-dialects also present" spring-boot \
    -Pcommunity-dialects || failed=1
run "eGovFrame 5.0.2 libraries, no dialect setting (Hibernate 6.6.12)" egovframe5 || failed=1
run "eGovFrame 5.0.2 libraries, dialect setting of eGovFrame 4" egovframe5 \
    -Djpa.database=org.hibernate.dialect.CUBRIDDialect || failed=1

# For comparison, so it does not count: the dialect that Hibernate ships
run "For comparison: Spring Boot 3.5.6 with the dialect shipped by Hibernate 6.6.29" spring-boot \
    -Pcommunity-dialects -Dspring.jpa.database-platform=org.hibernate.community.dialect.CUBRIDDialect \
    '-Dtest=!ItemRepositoryTest#cubridDialectIsUsed'

rm -f "$log"
exit "$failed"
