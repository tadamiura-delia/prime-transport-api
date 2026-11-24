package fr.delia.primetransport.referentiel;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * Administration des lieux de travail, réservée au rôle admin.
 */
@RestController
@RequestMapping("/api/admin/lieux")
public class LieuTravailAdminController {

	private final ReferentielAdminService service;

	public LieuTravailAdminController(ReferentielAdminService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public LieuTravailDto creerLieuTravail(@Valid @RequestBody LieuTravailCreationRequest request) {
		return service.creerLieuTravail(request);
	}

	@PutMapping("/{lieuCode}")
	public LieuTravailDto modifierLieuTravail(@PathVariable String lieuCode,
			@Valid @RequestBody LieuTravailModificationRequest request) {
		return service.modifierLieuTravail(lieuCode, request);
	}

	@DeleteMapping("/{lieuCode}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void supprimerLieuTravail(@PathVariable String lieuCode) {
		service.supprimerLieuTravail(lieuCode);
	}

}
