package com.fixflow.usuario;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Cadastros simultâneos com o mesmo e-mail passam pela verificação prévia e param no
 * índice único. Qualquer outra violação de integridade segue como erro 500.
 */
@RestControllerAdvice
class EmailDuplicadoHandler {

	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail emailDuplicado(DataIntegrityViolationException erro) {
		if (erro.getCause() instanceof ConstraintViolationException violacao
				&& "usuario_email_uk".equals(violacao.getConstraintName())) {
			return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, "E-mail já cadastrado");
		}
		throw erro;
	}

}
