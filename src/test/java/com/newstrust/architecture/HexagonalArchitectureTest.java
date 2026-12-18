package com.newstrust.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import jakarta.persistence.Entity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Testes arquiteturais inspirados no HexagonalArchitectureTest do MalhaAI:
 * garante que o nucleo do NewsTrust permaneca 100% puro, testavel e desacoplado
 * de Spring, JPA, Jackson e LangChain4j.
 */
class HexagonalArchitectureTest {

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.newstrust");
    }

    @Test
    void domainMustNotDependOnFrameworksOrOuterLayers() {
        noClasses()
                .that().resideInAPackage("..domain..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "..application..",
                        "..infrastructure..",
                        "org.springframework..",
                        "jakarta.persistence..",
                        "jakarta.servlet..",
                        "com.fasterxml.jackson..",
                        "dev.langchain4j.."
                )
                .because("O dominio hexagonal deve permanecer 100% Java puro, livre de frameworks e adapters")
                .check(classes);
    }

    @Test
    void applicationMustNotDependOnInfrastructureOrPersistenceFrameworks() {
        noClasses()
                .that().resideInAPackage("..application..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "..infrastructure..",
                        "jakarta.persistence..",
                        "jakarta.servlet..",
                        "com.fasterxml.jackson..",
                        "dev.langchain4j.."
                )
                .because("A camada de aplicacao deve orquestrar apenas dominio e portas, nunca infraestrutura")
                .check(classes);
    }

    @Test
    void webControllersMustOnlyDependOnInboundPorts() {
        noClasses()
                .that().resideInAPackage("..infrastructure.adapter.in.web..")
                .and().haveSimpleNameEndingWith("Controller")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "..domain.port.out..",
                        "..application.service..",
                        "..infrastructure.adapter.out.."
                )
                .because("Controllers REST devem acionar apenas inbound ports (domain.port.in)")
                .check(classes);
    }

    @Test
    void outboundAdaptersMustNotDependOnInboundAdapters() {
        noClasses()
                .that().resideInAPackage("..infrastructure.adapter.out..")
                .should().dependOnClassesThat()
                .resideInAPackage("..infrastructure.adapter.in..")
                .because("Adapters de saida nunca devem conhecer controllers ou filtros web")
                .check(classes);
    }

    @Test
    void jpaEntitiesMustLiveOnlyInPersistenceAdapter() {
        classes()
                .that().areAnnotatedWith(Entity.class)
                .should().resideInAPackage("..infrastructure.adapter.out.persistence..")
                .because("Entidades JPA sao detalhes de infraestrutura isolados na persistencia")
                .check(classes);
    }

    @Test
    void portContractsMustBeInterfaces() {
        classes()
                .that().resideInAnyPackage("..domain.port.in..", "..domain.port.out..")
                .and().haveSimpleNameEndingWith("UseCase")
                .or().haveSimpleNameEndingWith("Port")
                .should().beInterfaces()
                .because("Portas hexagonais de entrada e saida devem ser contratos (interfaces)")
                .check(classes);
    }
}
