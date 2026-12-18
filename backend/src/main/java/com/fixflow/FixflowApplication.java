package com.fixflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** Sem o usuário em memória padrão do Spring Boot: o login usa a tabela usuario. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class FixflowApplication {

	public static void main(String[] args) {
		SpringApplication.run(FixflowApplication.class, args);
	}

}
