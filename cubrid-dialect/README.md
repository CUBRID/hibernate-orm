# CUBRID dialect for Hibernate ORM 6.6 (proof of concept)

The `CUBRIDDialect` of Hibernate ORM 8.1 written against the API of 6.6, as a jar of its own. eGovFrame 5 and
Spring Boot 3.5 are on 6.6, and the dialect that 6.6 ships has none of the improvements made since.

It exists to measure what those improvements bring on 6.6 and how an application would use them. The
coordinates, the package and the version are placeholders. Nothing is published.

## Use

Add one dependency next to the CUBRID driver:

```xml
<dependency>
	<groupId>org.cubrid</groupId>
	<artifactId>cubrid-hibernate-dialect-66</artifactId>
	<version>0.1.0-SNAPSHOT</version>
	<scope>runtime</scope>
</dependency>
```

Hibernate then picks the dialect by itself when it connects to CUBRID, so `hibernate.dialect` can be left out.
A setting that still has the name of Hibernate 5, `org.hibernate.dialect.CUBRIDDialect`, works as well.

- One jar for Hibernate ORM 6.6.12 and later 6.6 releases, CUBRID 10.2 and later, and Java 17. Remove it when
  moving to Hibernate ORM 7.
- `hibernate-community-dialects` is not needed. If both jars are present and `hibernate.dialect` is not set, the
  first one on the class path wins, so name the class: `org.cubrid.hibernate.dialect.CUBRIDDialect`.

Left out, because 6.6 itself lacks what they need: the JSON functions and `generate_series` in HQL (added in 7.0),
and the quoting of CTE names and columns that are reserved words.

## Build and test

```
./gradlew -p cubrid-dialect build                  # from the root of the repository
./gradlew -p cubrid-dialect publishToMavenLocal
cubrid-dialect/samples/run.sh                      # needs the CUBRID of ./docker_db.sh cubrid
```

With `-Pdb=cubrid`, the tests of Hibernate ORM 6.6 in this repository run with this jar.

## Origin

Derived from the CUBRID classes of `hibernate-community-dialects` on the main branch of Hibernate ORM
(b4823696cea, Apache License 2.0), not from those of 6.6.
