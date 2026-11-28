package tr.com.yavuzduran;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class EstateSaasApplication {

	public static void main(String[] args) {
		SpringApplication.run(EstateSaasApplication.class, args);
	}

}
