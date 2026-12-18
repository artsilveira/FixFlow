package com.fixflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/**
 * O usuário em memória que o Spring Boot cria por padrão (com senha gerada no log)
 * fica desligado: a autenticação é própria, contra a tabela usuario.
 */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class FixflowApplication {

	public static void main(String[] args) {
		SpringApplication.run(FixflowApplication.class, args);
	}

}
