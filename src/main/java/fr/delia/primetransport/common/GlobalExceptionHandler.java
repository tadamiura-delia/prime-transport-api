package fr.delia.primetransport.common;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les exceptions métier en réponses HTTP au format ProblemDetail (RFC 9457). */
@RestControllerAdvice
public class GlobalExceptionHandler {

	/**
	 * Retourne une 404 Not Found
	 */
	@ExceptionHandler(RessourceIntrouvableException.class)
	ProblemDetail ressourceIntrouvable(RessourceIntrouvableException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, exception.getMessage());
	}

	/**
	 * Retourne une 400 Bad Request
	 */
	@ExceptionHandler(RequeteInvalideException.class)
	ProblemDetail requeteInvalide(RequeteInvalideException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
	}

	/**
	 * Retourne une 409 Conflict
	 */
	@ExceptionHandler(ConflitException.class)
	ProblemDetail conflit(ConflitException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, exception.getMessage());
	}

	/**
	 * Retourne une 409 Conflict suite au contrôle SQL
	 */
	@ExceptionHandler(DataIntegrityViolationException.class)
	ProblemDetail contrainteDeDonneesViolee(DataIntegrityViolationException exception) {
		return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT,
				"Opération impossible : elle entre en conflit avec des données existantes.");
	}

}
