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
 * Administration des moyens de transports, réservée au rôle admin
 */
@RestController
@RequestMapping("/api/admin/transports")
public class MoyenTransportAdminController {

	private final ReferentielAdminService service;

	public MoyenTransportAdminController(ReferentielAdminService service) {
		this.service = service;
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public MoyenTransportDto creerMoyenTransport(@Valid @RequestBody MoyenTransportCreationRequest request) {
		return service.creerMoyenTransport(request);
	}

	@PutMapping("/{moyenTransportCode}")
	public MoyenTransportDto modifierMoyenTransport(@PathVariable String moyenTransportCode,
			@Valid @RequestBody MoyenTransportModificationRequest request) {
		return service.modifierMoyenTransport(moyenTransportCode, request);
	}

	@DeleteMapping("/{moyenTransportCode}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void supprimerMoyenTransport(@PathVariable String moyenTransportCode) {
		service.supprimerMoyenTransport(moyenTransportCode);
	}

}
