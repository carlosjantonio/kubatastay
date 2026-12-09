package ao.kubatastay;

import org.springframework.boot.SpringApplication;

public class TestKubataStayApplication {

	public static void main(String[] args) {
		SpringApplication.from(KubataStayApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
