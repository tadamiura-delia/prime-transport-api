package fr.delia.primetransport.referentiel;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Requete pour créer un moyen de transport.
 */
public record MoyenTransportCreationRequest(
		@NotBlank @Size(max = 50) @Pattern(regexp = "[a-z0-9]++(?:-[a-z0-9]++)*+") String code,
		@NotBlank @Size(max = 255) String libelle, @NotNull @PositiveOrZero Integer ordre) {
}
