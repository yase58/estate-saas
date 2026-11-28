package tr.com.yavuzduran;

import org.springframework.boot.SpringApplication;

public class TestEstateSaasApplication {

	public static void main(String[] args) {
		SpringApplication.from(EstateSaasApplication::main)
			.with(TestcontainersConfiguration.class)
			.run("--spring.profiles.active=test");
	}

}
