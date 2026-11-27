package fr.delia.primetransport.referentiel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import fr.delia.primetransport.TestcontainersConfiguration;
import fr.delia.primetransport.configuration.JourTypeRepository;

/**
 * Administration des moyens de transport. La table contient les 2 transports de la
 * migration V1, dont les autres tests ont besoin : ces tests ne créent, modifient et
 * suppriment que {@code trottinette}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class MoyenTransportAdminControllerTests {

	private static final String TRANSPORT_TEST = "trottinette";

	private static final String CREATION_TRANSPORT_TEST = """
			{ "code": "trottinette", "libelle": "Trottinette", "ordre": 99 }
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private MoyenTransportRepository transportRepository;

	@Autowired
	private JourTypeRepository jourTypeRepository;

	/**
	 * Avant et après chaque test, pour ne rien laisser aux autres classes de test (celle
	 * des référentiels compte les transports). Les jours type d'abord : tant qu'un jour
	 * type pointe vers trottinette, la clé étrangère interdit de le supprimer.
	 */
	@BeforeEach
	@AfterEach
	void supprimerLeTransportDeTest() {
		jourTypeRepository.deleteAll();
		transportRepository.deleteById(TRANSPORT_TEST);
	}

	@Test
	void creerMoyenTransportRenvoie201EtLeTransportApparaitDansLaListe() {
		creerTransportDeTest();

		assertThat(mvc.get().uri("/api/referentiels/transports").with(jwt())).hasStatus(HttpStatus.OK)
			.bodyJson()
			.extractingPath("$[*].code")
			.asArray()
			.contains(TRANSPORT_TEST);
	}

	@Test
	void creerMoyenTransportAvecUnCodeExistantRenvoie409() {
		assertThat(mvc.post()
			.uri("/api/admin/transports")
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{ "code": "velo", "libelle": "Doublon", "ordre": 1 }
					""")).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.detail")
			.asString()
			.contains("velo");
	}

	@ParameterizedTest
	@ValueSource(strings = { """
			{ "code": "Trottinette", "libelle": "Majuscules", "ordre": 1 }
			""", """
			{ "code": "trotti nette", "libelle": "Espace", "ordre": 1 }
			""", """
			{ "code": "trottinette", "libelle": "", "ordre": 1 }
			""", """
			{ "code": "trottinette", "libelle": "Ordre absent" }
			""", """
			{ "code": "trottinette", "libelle": "Ordre négatif", "ordre": -1 }
			""" })
	void creerMoyenTransportInvalideRenvoie400(String corps) {
		assertThat(mvc.post()
			.uri("/api/admin/transports")
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content(corps)).hasStatus(HttpStatus.BAD_REQUEST);

		assertThat(transportRepository.existsById(TRANSPORT_TEST)).isFalse();
	}

	@Test
	void modifierMoyenTransportAccepteUnLibelleLibre() {
		creerTransportDeTest();

		assertThat(mvc.put()
			.uri("/api/admin/transports/{code}", TRANSPORT_TEST)
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{ "libelle": "Trottinette (électrique ou non)", "ordre": 42 }
					""")).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
					{ "code": "trottinette", "libelle": "Trottinette (électrique ou non)", "ordre": 42 }
					""");

		assertThat(transportRepository.findById(TRANSPORT_TEST)).hasValueSatisfying(transport -> {
			assertThat(transport.getLibelle()).isEqualTo("Trottinette (électrique ou non)");
			assertThat(transport.getOrdre()).isEqualTo(42);
		});
	}

	@Test
	void modifierMoyenTransportInconnuRenvoie404() {
		assertThat(mvc.put()
			.uri("/api/admin/transports/{code}", "transport-inconnu")
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{ "libelle": "Peu importe", "ordre": 1 }
					""")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void supprimerMoyenTransportRenvoie204EtLeSupprime() {
		creerTransportDeTest();

		assertThat(mvc.delete().uri("/api/admin/transports/{code}", TRANSPORT_TEST).with(admin()))
			.hasStatus(HttpStatus.NO_CONTENT);

		assertThat(transportRepository.existsById(TRANSPORT_TEST)).isFalse();
	}

	@Test
	void supprimerMoyenTransportInconnuRenvoie404() {
		assertThat(mvc.delete().uri("/api/admin/transports/{code}", "transport-inconnu").with(admin()))
			.hasStatus(HttpStatus.NOT_FOUND);
	}

	/**
	 * La trottinette est posée un lundi : le samedi ne servirait à rien, le service
	 * enregistre le week-end en congés/férié sans transport, quoi que dise la requête.
	 */
	@Test
	void supprimerMoyenTransportUtiliseRenvoie409() {
		creerTransportDeTest();
		assertThat(mvc.put()
			.uri("/api/me/semaine-type")
			.with(utilisateur("alice"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{ "jours": [
						{ "jour": 0, "lieuCode": "conges-ferie" },
						{ "jour": 1, "lieuCode": "agence-rennes", "transportCode": "trottinette" },
						{ "jour": 2, "lieuCode": "teletravail" },
						{ "jour": 3, "lieuCode": "teletravail" },
						{ "jour": 4, "lieuCode": "teletravail" },
						{ "jour": 5, "lieuCode": "teletravail" },
						{ "jour": 6, "lieuCode": "conges-ferie" }
					] }
					""")).hasStatus(HttpStatus.OK);

		assertThat(mvc.delete().uri("/api/admin/transports/{code}", TRANSPORT_TEST).with(admin()))
			.hasStatus(HttpStatus.CONFLICT);

		assertThat(transportRepository.existsById(TRANSPORT_TEST)).isTrue();
	}

	@Test
	void creerMoyenTransportSansRoleAdminRenvoie403() {
		assertThat(mvc.post()
			.uri("/api/admin/transports")
			.with(utilisateur("alice"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(CREATION_TRANSPORT_TEST)).hasStatus(HttpStatus.FORBIDDEN);

		assertThat(transportRepository.existsById(TRANSPORT_TEST)).isFalse();
	}

	/** Crée trottinette par l'API, comme le ferait un administrateur. */
	private void creerTransportDeTest() {
		assertThat(mvc.post()
			.uri("/api/admin/transports")
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content(CREATION_TRANSPORT_TEST)).hasStatus(HttpStatus.CREATED);
	}

	/** Un administrateur : seul le rôle admin compte pour /api/admin/**. */
	private static RequestPostProcessor admin() {
		return jwt().jwt(jeton -> jeton.subject("bob")).authorities(new SimpleGrantedAuthority("ROLE_admin"));
	}

	/** Un utilisateur connecté, avec le rôle user. */
	private static RequestPostProcessor utilisateur(String sub) {
		return jwt().jwt(jeton -> jeton.subject(sub)).authorities(new SimpleGrantedAuthority("ROLE_user"));
	}

}
