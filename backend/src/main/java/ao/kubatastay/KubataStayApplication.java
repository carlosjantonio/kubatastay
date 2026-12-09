package ao.kubatastay;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class KubataStayApplication {

	public static void main(String[] args) {
		SpringApplication.run(KubataStayApplication.class, args);
	}

}
