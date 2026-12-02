package com.societyos;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

/**
 * Global ArchUnit boundary enforcement across every module in Society OS.
 *
 * <p>Uses explicit JUnit 5 {@code @Test} methods with {@link ClassFileImporter} so Maven Surefire
 * visibly runs and enforces every layer invariant across {@code domain}, {@code infrastructure},
 * {@code application}, and {@code api}.
 */
class ArchitectureTest {

    private static final String PKG_JPA = "jakarta.persistence..";

    private static final JavaClasses MAIN_CLASSES = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages("com.societyos");

    @Test
    void controllersMustNotDependOnPersistenceJdbcOrInfrastructure() {
        noClasses().that().resideInAPackage("..api..")
            .and().resideOutsideOfPackage("..shared.api..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "..infrastructure..",
                "..audit..",
                "..notifications..",
                "org.springframework.jdbc..",
                PKG_JPA
            )
            .check(MAIN_CLASSES);

        noClasses().that().haveSimpleNameEndingWith("Controller")
            .should().dependOnClassesThat().haveSimpleName("DbSupport")
            .check(MAIN_CLASSES);
    }

    @Test
    void controllersMustNeverDeclareTransactionalMethods() {
        noClasses().that().haveSimpleNameEndingWith("Controller")
            .should().dependOnClassesThat().haveFullyQualifiedName(
                "org.springframework.transaction.annotation.Transactional"
            )
            .check(MAIN_CLASSES);
    }

    @Test
    void domainPackagesMustNotDependOnOuterLayers() {
        noClasses().that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "..infrastructure..",
                "..application..",
                "..api..",
                PKG_JPA
            )
            .check(MAIN_CLASSES);
    }

    @Test
    void applicationServicesMustNotExposeJpaOrRawJdbc() {
        noClasses().that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                "..infrastructure.persistence..",
                "org.springframework.jdbc..",
                PKG_JPA
            )
            .check(MAIN_CLASSES);
    }

    @Test
    void repositoriesMustNeverDeclareTransactional() {
        noClasses().that().areAnnotatedWith(Repository.class)
            .should().beAnnotatedWith(Transactional.class)
            .check(MAIN_CLASSES);

        noMethods().that().areDeclaredInClassesThat().areAnnotatedWith(Repository.class)
            .should().beAnnotatedWith(Transactional.class)
            .check(MAIN_CLASSES);
    }

    @Test
    void controllersMustNotSniffRequestUriForBusinessRouting() {
        noClasses().that().areAnnotatedWith(RestController.class)
            .should().callMethod(HttpServletRequest.class, "getRequestURI")
            .check(MAIN_CLASSES);
    }
}
