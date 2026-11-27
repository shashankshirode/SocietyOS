package com.societyos;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "com.societyos", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    @ArchTest
    static final ArchRule controllersShouldNotDependOnPersistence =
        noClasses().that().resideInAPackage("..society.api..")
            .should().dependOnClassesThat().resideInAPackage("..society.infrastructure.persistence..");

    @ArchTest
    static final ArchRule domainShouldNotDependOnInfrastructureOrApi =
        noClasses().that().resideInAPackage("..society.domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..society.infrastructure..", "..society.api..");

    @ArchTest
    static final ArchRule servicesShouldNotExposeJpaEntities =
        noClasses().that().resideInAPackage("..society.application..")
            .should().dependOnClassesThat().resideInAPackage("..society.infrastructure.persistence..");
}
