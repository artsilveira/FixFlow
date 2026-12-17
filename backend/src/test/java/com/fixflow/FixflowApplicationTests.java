package com.fixflow;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class FixflowApplicationTests {

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void aplicacaoSobeComTodasAsMigrationsAplicadas() {
		Integer aplicadas = jdbc.queryForObject(
				"select count(*) from flyway_schema_history where success", Integer.class);
		Integer comFalha = jdbc.queryForObject(
				"select count(*) from flyway_schema_history where not success", Integer.class);

		assertThat(aplicadas).isPositive();
		assertThat(comFalha).isZero();
	}

}
