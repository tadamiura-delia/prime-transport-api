package fr.delia.primetransport.referentiel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Requete pour modifier un moyen de transport.
 */
public record MoyenTransportModificationRequest(@NotBlank @Size(max = 255) String libelle,
		@NotNull @PositiveOrZero Integer ordre) {
}
