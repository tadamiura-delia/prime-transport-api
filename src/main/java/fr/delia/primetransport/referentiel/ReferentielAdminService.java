package fr.delia.primetransport.referentiel;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fr.delia.primetransport.common.ConflitException;
import fr.delia.primetransport.common.RessourceIntrouvableException;

/** Administration des référentiels : création, modification et suppression. */
@Service
@Transactional
public class ReferentielAdminService {

	private final LieuTravailRepository lieuTravailRepository;

	private final MoyenTransportRepository moyenTransportRepository;

	public ReferentielAdminService(LieuTravailRepository lieuTravailRepository,
			MoyenTransportRepository moyenTransportRepository) {
		this.lieuTravailRepository = lieuTravailRepository;
		this.moyenTransportRepository = moyenTransportRepository;
	}

	/**
	 * Crée un lieu de travail
	 * @throws ConflitException si un lieu porte déjà ce code
	 */
	public LieuTravailDto creerLieuTravail(LieuTravailCreationRequest request) {
		if (lieuTravailRepository.existsById(request.code())) {
			throw new ConflitException("Un lieu de travail existe déjà avec ce code : " + request.code());
		}

		LieuTravail lieu = new LieuTravail(request.code(), request.libelle(), request.ordre());
		return LieuTravailDto.from(lieuTravailRepository.save(lieu));
	}

	/**
	 * Modifie un lieu de travail
	 * @throws RessourceIntrouvableException si un lieu est inconnu
	 */
	public LieuTravailDto modifierLieuTravail(String lieuCode, LieuTravailModificationRequest request) {
		LieuTravail lieu = lieuTravailRepository.findById(lieuCode)
			.orElseThrow(() -> new RessourceIntrouvableException("Lieu de travail inconnu : " + lieuCode));

		lieu.setLibelle(request.libelle());
		lieu.setOrdre(request.ordre());

		return LieuTravailDto.from(lieu);
	}

	/**
	 * Supprime un lieu de travail
	 * @throws RessourceIntrouvableException si un lieu est inconnu
	 * @throws ConflitException si le lieu est un lieu systeme
	 */
	public void supprimerLieuTravail(String code) {
		LieuTravail lieu = lieuTravailRepository.findById(code)
			.orElseThrow(() -> new RessourceIntrouvableException("Lieu de travail inconnu : " + code));

		if (lieu.isSysteme()) {
			throw new ConflitException(
					"Ce lieu " + lieu.getCode() + " est utilisé par l'application et ne peut pas être supprimé");
		}

		lieuTravailRepository.delete(lieu);
		lieuTravailRepository.flush();
	}

	/**
	 * Crée un moyen de transport.
	 * @throws ConflitException si un moyen de transport porte déjà ce code.
	 */
	public MoyenTransportDto creerMoyenTransport(MoyenTransportCreationRequest request) {
		if (moyenTransportRepository.existsById(request.code())) {
			throw new ConflitException("Un moyen de transport existe déjà avec ce code : " + request.code());
		}
		MoyenTransport moyenTransport = new MoyenTransport(request.code(), request.libelle(), request.ordre());
		return MoyenTransportDto.from(moyenTransportRepository.save(moyenTransport));
	}

	/**
	 * Modifie un moyen de transport.
	 * @throws RessourceIntrouvableException si un code est inconnu.
	 */
	public MoyenTransportDto modifierMoyenTransport(String moyenTransportCode,
			MoyenTransportModificationRequest request) {
		MoyenTransport moyenTransport = moyenTransportRepository.findById(moyenTransportCode)
			.orElseThrow(() -> new RessourceIntrouvableException("Moyen de transport inconnu : " + moyenTransportCode));

		moyenTransport.setLibelle(request.libelle());
		moyenTransport.setOrdre(request.ordre());

		return MoyenTransportDto.from(moyenTransport);
	}

	/**
	 * Supprime un moyen de transport.
	 * @throws RessourceIntrouvableException si le moyen de transport est inconnu.
	 */
	public void supprimerMoyenTransport(String codeMoyenTransport) {
		MoyenTransport moyenTransport = moyenTransportRepository.findById(codeMoyenTransport)
			.orElseThrow(() -> new RessourceIntrouvableException("Moyen de transport inconnu : " + codeMoyenTransport));

		moyenTransportRepository.delete(moyenTransport);
		moyenTransportRepository.flush();
	}

}
