package com.codeatlas.analysis;

import com.codeatlas.entity.ParsingStatus;
import com.codeatlas.entity.RelationshipType;
import com.codeatlas.entity.RepositoryFile;
import com.codeatlas.entity.ResolutionStatus;
import com.codeatlas.entity.SymbolType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JavaSourceAnalyzerTest {

    private final JavaSourceAnalyzer analyzer = new JavaSourceAnalyzer();

    @Test
    void parsesClassesInterfacesEnumsRecordsNestedTypesSpringAnnotationsAndDependencies() {
        RepositoryFile ifaceFile = javaFile("src/main/java/com/acme/OrderPort.java", """
                package com.acme;

                public interface OrderPort {
                    OrderStatus findStatus(String id);
                }
                """);

        RepositoryFile enumFile = javaFile("src/main/java/com/acme/OrderStatus.java", """
                package com.acme;

                public enum OrderStatus {
                    PENDING, CONFIRMED
                }
                """);

        RepositoryFile recordFile = javaFile("src/main/java/com/acme/OrderDto.java", """
                package com.acme;

                public record OrderDto(String id, OrderStatus status) {
                }
                """);

        RepositoryFile serviceFile = javaFile("src/main/java/com/acme/OrderService.java", """
                package com.acme;

                import static java.util.Objects.requireNonNull;
                import java.util.*;
                import org.springframework.stereotype.Service;
                import org.springframework.beans.factory.annotation.Autowired;

                @Service
                public class OrderService extends BaseService implements OrderPort {

                    @Autowired
                    private OrderRepository orderRepository;

                    public OrderService(OrderRepository orderRepository) {
                        this.orderRepository = requireNonNull(orderRepository);
                    }

                    @Override
                    public OrderStatus findStatus(String id) {
                        OrderDto dto = new OrderDto(id, OrderStatus.PENDING);
                        return dto.status();
                    }

                    public static class AuditEntry<T> {
                        private T payload;
                    }
                }
                """);

        RepositoryFile controllerFile = javaFile("src/main/java/com/acme/OrderController.java", """
                package com.acme;

                import org.springframework.web.bind.annotation.*;

                @RestController
                @RequestMapping("/api/orders")
                public class OrderController {

                    private final OrderService orderService;

                    public OrderController(OrderService orderService) {
                        this.orderService = orderService;
                    }

                    @GetMapping("/{id}")
                    public OrderStatus getStatus(@PathVariable String id) {
                        return orderService.findStatus(id);
                    }
                }
                """);

        var output = analyzer.analyze(List.of(ifaceFile, enumFile, recordFile, serviceFile, controllerFile));

        assertThat(output.files()).hasSize(5);
        assertThat(output.files()).allMatch(f -> f.parsingStatus() == ParsingStatus.PARSED);

        var serviceResult = output.files().stream()
                .filter(f -> f.fileName().equals("OrderService.java"))
                .findFirst()
                .orElseThrow();

        assertThat(serviceResult.packageName()).isEqualTo("com.acme");
        assertThat(serviceResult.classCount()).isEqualTo(2); // OrderService + nested AuditEntry
        assertThat(serviceResult.constructorCount()).isEqualTo(1);
        assertThat(serviceResult.methodCount()).isEqualTo(1);
        assertThat(serviceResult.fieldCount()).isEqualTo(2);
        assertThat(serviceResult.importsSummary()).contains("static java.util.Objects.requireNonNull");
        assertThat(serviceResult.importsSummary()).contains("java.util.*");

        assertThat(serviceResult.symbols())
                .anySatisfy(sym -> {
                    assertThat(sym.symbolName()).isEqualTo("OrderService");
                    assertThat(sym.symbolType()).isEqualTo(SymbolType.CLASS);
                    assertThat(sym.springAnnotations()).contains("@Service");
                });
        assertThat(serviceResult.symbols())
                .anySatisfy(sym -> {
                    assertThat(sym.symbolName()).isEqualTo("AuditEntry");
                    assertThat(sym.symbolType()).isEqualTo(SymbolType.CLASS);
                    assertThat(sym.parentSymbolName()).isEqualTo("OrderService");
                });
        assertThat(serviceResult.symbols())
                .anySatisfy(sym -> {
                    assertThat(sym.symbolName()).isEqualTo("orderRepository");
                    assertThat(sym.symbolType()).isEqualTo(SymbolType.FIELD);
                    assertThat(sym.springAnnotations()).contains("@Autowired");
                });

        var controllerResult = output.files().stream()
                .filter(f -> f.fileName().equals("OrderController.java"))
                .findFirst()
                .orElseThrow();
        assertThat(controllerResult.symbols())
                .anySatisfy(sym -> {
                    assertThat(sym.symbolName()).isEqualTo("OrderController");
                    assertThat(sym.springAnnotations()).contains("@RestController");
                    assertThat(sym.springAnnotations()).contains("@RequestMapping");
                });
        assertThat(controllerResult.symbols())
                .anySatisfy(sym -> {
                    assertThat(sym.symbolName()).isEqualTo("getStatus");
                    assertThat(sym.symbolType()).isEqualTo(SymbolType.METHOD);
                    assertThat(sym.springAnnotations()).contains("@GetMapping");
                });

        assertThat(output.relationships())
                .anySatisfy(rel -> {
                    assertThat(rel.sourceSymbol()).isEqualTo("com.acme.OrderService");
                    assertThat(rel.relationshipType()).isEqualTo(RelationshipType.EXTENDS);
                    assertThat(rel.targetName()).isEqualTo("BaseService");
                    assertThat(rel.resolutionStatus()).isEqualTo(ResolutionStatus.UNRESOLVED);
                });
        assertThat(output.relationships())
                .anySatisfy(rel -> {
                    assertThat(rel.sourceSymbol()).isEqualTo("com.acme.OrderService");
                    assertThat(rel.relationshipType()).isEqualTo(RelationshipType.IMPLEMENTS);
                    assertThat(rel.targetQualifiedName()).isEqualTo("com.acme.OrderPort");
                    assertThat(rel.resolutionStatus()).isEqualTo(ResolutionStatus.RESOLVED);
                });
        assertThat(output.relationships())
                .anySatisfy(rel -> {
                    assertThat(rel.sourceSymbol()).isEqualTo("com.acme.OrderService");
                    assertThat(rel.relationshipType()).isEqualTo(RelationshipType.OBJECT_CREATION);
                    assertThat(rel.targetQualifiedName()).isEqualTo("com.acme.OrderDto");
                    assertThat(rel.resolutionStatus()).isEqualTo(ResolutionStatus.RESOLVED);
                });
        assertThat(output.relationships())
                .anySatisfy(rel -> {
                    assertThat(rel.sourceSymbol()).isEqualTo("com.acme.OrderController");
                    assertThat(rel.relationshipType()).isEqualTo(RelationshipType.METHOD_INVOCATION);
                    assertThat(rel.targetQualifiedName()).isEqualTo("com.acme.OrderService#findStatus");
                    assertThat(rel.resolutionStatus()).isEqualTo(ResolutionStatus.RESOLVED);
                });
    }

    @Test
    void malformedJavaFileDoesNotStopAnalysisOfValidFiles() {
        RepositoryFile broken = javaFile("src/main/java/com/acme/Broken.java", """
                package com.acme;
                public class Broken {
                    public void oops( {
                """);

        RepositoryFile valid = javaFile("src/main/java/com/acme/Healthy.java", """
                package com.acme;
                public class Healthy {
                    private int count;
                    public int getCount() { return count; }
                }
                """);

        var output = analyzer.analyze(List.of(broken, valid));

        assertThat(output.files()).hasSize(2);
        assertThat(output.files())
                .filteredOn(f -> f.fileName().equals("Broken.java"))
                .singleElement()
                .satisfies(f -> {
                    assertThat(f.parsingStatus()).isEqualTo(ParsingStatus.FAILED);
                    assertThat(f.parsingError()).isNotBlank();
                });

        assertThat(output.files())
                .filteredOn(f -> f.fileName().equals("Healthy.java"))
                .singleElement()
                .satisfies(f -> {
                    assertThat(f.parsingStatus()).isEqualTo(ParsingStatus.PARSED);
                    assertThat(f.classCount()).isEqualTo(1);
                    assertThat(f.methodCount()).isEqualTo(1);
                    assertThat(f.fieldCount()).isEqualTo(1);
                });
    }

    private static RepositoryFile javaFile(String path, String content) {
        RepositoryFile file = new RepositoryFile();
        file.setId(UUID.randomUUID());
        file.setFilePath(path);
        file.setFileName(path.substring(path.lastIndexOf('/') + 1));
        file.setFileExtension("java");
        file.setBlobSha("sha-test");
        file.setFileSize(content.length());
        file.setDetectedLanguage("Java");
        file.setFileContent(content);
        return file;
    }
}
