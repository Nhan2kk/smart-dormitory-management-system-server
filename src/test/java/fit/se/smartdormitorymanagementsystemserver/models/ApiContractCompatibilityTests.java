package fit.se.smartdormitorymanagementsystemserver.models;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.type.classreading.CachingMetadataReaderFactory;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** Captured before service consolidation: routes, security, request/response types and DTO fields. */
class ApiContractCompatibilityTests extends RelationshipApiTestSupport {
    @Autowired
    @org.springframework.beans.factory.annotation.Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping handlers;

    @Test
    void serviceConsolidationKeepsTheExistingHttpContract() throws Exception {
        var actual = new TreeSet<String>();
        handlers.getHandlerMethods().forEach((mapping, handler) -> {
            if (!handler.getBeanType().getPackageName().startsWith("fit.se.smartdormitorymanagementsystemserver.controller")) return;
            var method = handler.getMethod();
            actual.add("HTTP|" + mapping + "|" + method.getGenericReturnType().getTypeName()
                    + "|" + Arrays.stream(method.getGenericParameterTypes()).map(java.lang.reflect.Type::getTypeName).collect(Collectors.joining(","))
                    + "|" + annotations(method.getAnnotations())
                    + "|" + Arrays.stream(method.getParameterAnnotations()).map(ApiContractCompatibilityTests::annotations).collect(Collectors.joining(";"))
                    + "|" + annotations(handler.getBeanType().getAnnotations()));
        });
        var metadata = new CachingMetadataReaderFactory();
        for (var resource : new PathMatchingResourcePatternResolver().getResources(
                "classpath*:fit/se/smartdormitorymanagementsystemserver/dto/**/*.class")) {
            Class<?> type = Class.forName(metadata.getMetadataReader(resource).getClassMetadata().getClassName());
            for (var field : type.getDeclaredFields()) {
                if (field.isSynthetic() || Modifier.isStatic(field.getModifiers())) continue;
                actual.add("DTO|" + type.getName() + "|" + field.getName() + "|" + field.getGenericType().getTypeName()
                        + "|" + annotations(field.getAnnotations()));
            }
        }
        Files.write(Path.of("target/api-contract.actual.txt"), actual);
        assertEquals(new TreeSet<>(Files.readAllLines(Path.of("src/test/resources/api-contract-baseline.txt"))), actual);
    }

    private static String annotations(java.lang.annotation.Annotation[] annotations) {
        return Arrays.stream(annotations).map(Object::toString).map(ApiContractCompatibilityTests::canonicalAnnotation)
                .sorted().collect(Collectors.joining(","));
    }

    // Annotation.toString() does not guarantee attribute order across JVM launches.
    private static String canonicalAnnotation(String text) {
        int opening = text.indexOf('(');
        var attributes = new TreeSet<String>();
        int start = opening + 1;
        int depth = 0;
        boolean quoted = false;
        boolean escaped = false;
        for (int i = start; i < text.length() - 1; i++) {
            char c = text.charAt(i);
            if (escaped) { escaped = false; continue; }
            if (c == '\\') { escaped = true; continue; }
            if (c == '"') { quoted = !quoted; continue; }
            if (quoted) continue;
            if (c == '{' || c == '(' || c == '[') depth++;
            if (c == '}' || c == ')' || c == ']') depth--;
            if (c == ',' && depth == 0) {
                attributes.add(text.substring(start, i).trim());
                start = i + 1;
            }
        }
        attributes.add(text.substring(start, text.length() - 1).trim());
        return text.substring(0, opening + 1) + String.join(", ", attributes) + ")";
    }
}
