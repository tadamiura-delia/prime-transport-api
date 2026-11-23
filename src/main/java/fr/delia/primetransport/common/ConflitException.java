package fr.delia.primetransport.common;

/**
 * L'action est impossible dans l'état actuel des données. Traduite en 409.
 */
public class ConflitException extends RuntimeException {

	public ConflitException(String message) {
		super(message);
	}

}
