package fr.delia.primetransport.referentiel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Requête pour modifier un lieu de travail. Le code, dans l'URL, ne se modifie pas.
 */
public record LieuTravailModificationRequest(@NotBlank @Size(max = 255) String libelle,
		@NotNull @PositiveOrZero Integer ordre) {
}
