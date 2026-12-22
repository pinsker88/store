package com.example.store;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noFields;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.CompositeArchRule;
import org.springframework.beans.factory.annotation.Autowired;

@AnalyzeClasses(
    packages = "com.example.store",
    importOptions = ImportOption.DoNotIncludeTests.class)
@SuppressWarnings("PMD.TestClassWithoutTestCases")
class ArchitectureTest {
  private static final String WEB_PACKAGE = "..web..";
  private static final String REPOSITORY_PACKAGE = "..repository..";
  private static final String SERVICE_PACKAGE = "..service..";
  private static final String ENTITY_PACKAGE = "..entity..";

  @ArchTest
  static final ArchRule LAYERS =
      CompositeArchRule.of(
              noClasses()
                  .that()
                  .resideInAPackage(WEB_PACKAGE)
                  .should()
                  .dependOnClassesThat()
                  .resideInAPackage(REPOSITORY_PACKAGE)
                  .allowEmptyShould(true))
          .and(
              noClasses()
                  .that()
                  .resideInAPackage(SERVICE_PACKAGE)
                  .should()
                  .dependOnClassesThat()
                  .resideInAPackage(WEB_PACKAGE)
                  .allowEmptyShould(true))
          .and(
              noClasses()
                  .that()
                  .resideInAPackage(REPOSITORY_PACKAGE)
                  .should()
                  .dependOnClassesThat()
                  .resideInAnyPackage(WEB_PACKAGE, SERVICE_PACKAGE)
                  .allowEmptyShould(true));

  @ArchTest
  static final ArchRule SPRING_COMPONENT_PACKAGES =
      CompositeArchRule.of(
              classes()
                  .that()
                  .areAnnotatedWith("org.springframework.web.bind.annotation.RestController")
                  .should()
                  .resideInAPackage(WEB_PACKAGE)
                  .allowEmptyShould(true))
          .and(
              classes()
                  .that()
                  .areAnnotatedWith("org.springframework.stereotype.Controller")
                  .should()
                  .resideInAPackage(WEB_PACKAGE)
                  .allowEmptyShould(true))
          .and(
              classes()
                  .that()
                  .areAnnotatedWith("org.springframework.web.bind.annotation.RestControllerAdvice")
                  .should()
                  .resideInAPackage(WEB_PACKAGE)
                  .allowEmptyShould(true))
          .and(
              classes()
                  .that()
                  .areAnnotatedWith("org.springframework.stereotype.Service")
                  .should()
                  .resideInAPackage(SERVICE_PACKAGE)
                  .allowEmptyShould(true))
          .and(
              classes()
                  .that()
                  .areAnnotatedWith("org.springframework.stereotype.Repository")
                  .should()
                  .resideInAPackage(REPOSITORY_PACKAGE)
                  .allowEmptyShould(true))
          .and(
              classes()
                  .that()
                  .areAnnotatedWith("jakarta.persistence.Entity")
                  .should()
                  .resideInAPackage(ENTITY_PACKAGE)
                  .allowEmptyShould(true));

  @ArchTest
  static final ArchRule CONSTRUCTOR_INJECTION =
      noFields()
          .should()
          .beAnnotatedWith(Autowired.class)
          .orShould()
          .beAnnotatedWith("jakarta.inject.Inject")
          .orShould()
          .beAnnotatedWith("jakarta.annotation.Resource")
          .allowEmptyShould(true);
}
