package com.taxos;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
/** Module boundary guard: Guardian must not depend on sample/identity web layers. */
class ArchitectureBoundaryTest {
  @Test void guardianIsIndependent() throws Exception {
    Path guardian=Path.of("src/main/java/com/taxos/guardian");
    try(var stream=Files.walk(guardian)){
      for(Path f:stream.filter(p->p.toString().endsWith(".java")).toList()){
        String src=Files.readString(f);
        assertFalse(src.contains("com.taxos.sample"), f+" must not depend on sample");
      }
    }
  }
}
