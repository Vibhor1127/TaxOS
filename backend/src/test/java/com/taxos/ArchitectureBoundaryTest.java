package com.taxos;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/** Meaningful module-boundary rules (replaces source-text check). */
class ArchitectureBoundaryTest {
    private final JavaClasses classes = new ClassFileImporter().importPackages("com.taxos");

    @Test
    void guardianDoesNotDependOnSampleOrIdentityWeb() {
        ArchRule rule = noClasses().that().haveSimpleName("GuardianService")
                .should().dependOnClassesThat().resideInAnyPackage("..sample..", "..identity..");
        rule.check(classes);
    }

    @Test
    void auditDoesNotDependOnBusinessModules() {
        ArchRule rule = noClasses().that().resideInAPackage("..audit..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("..sample..", "..guardian..", "..platform..");
        rule.check(classes);
    }

    @Test
    void sampleDoesNotDependOnGuardianInternals() {
        ArchRule rule = noClasses().that().resideInAPackage("..sample..")
                .should().dependOnClassesThat().resideInAPackage("..guardian..");
        rule.check(classes);
    }
}
