package ao.kubatastay;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

@Import(TestcontainersConfiguration.class)
/** Needs Docker: runs against PostgreSQL 18 in Testcontainers. */
@Tag("db")
@SpringBootTest
class KubataStayApplicationTests {

	@Test
	void contextLoads() {
	}

}
