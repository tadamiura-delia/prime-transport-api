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
import fr.delia.primetransport.configuration.DistanceLieuRepository;

/**
 * Administration des lieux. La table contient les 6 lieux de la migration V1, dont les
 * autres tests ont besoin : ces tests ne créent, modifient et suppriment que
 * {@code agence-test}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LieuTravailAdminControllerTests {

	private static final String LIEU_TEST = "agence-test";

	private static final String CREATION_LIEU_TEST = """
			{ "code": "agence-test", "libelle": "Agence de test", "ordre": 99 }
			""";

	@Autowired
	private MockMvcTester mvc;

	@Autowired
	private LieuTravailRepository lieuRepository;

	@Autowired
	private DistanceLieuRepository distanceRepository;

	/**
	 * Avant et après chaque test, pour ne rien laisser aux autres classes de test (celle
	 * des référentiels compte les lieux). Les distances d'abord : tant qu'une distance
	 * pointe vers agence-test, la clé étrangère interdit de le supprimer.
	 */
	@BeforeEach
	@AfterEach
	void supprimerLeLieuDeTest() {
		distanceRepository.deleteAll();
		lieuRepository.deleteById(LIEU_TEST);
	}

	@Test
	void creerLieuTravailRenvoie201EtLeLieuApparaitDansLaListe() {
		creerLieuDeTest();

		assertThat(mvc.get().uri("/api/referentiels/lieux").with(jwt())).hasStatus(HttpStatus.OK)
			.bodyJson()
			.extractingPath("$[*].code")
			.asArray()
			.contains(LIEU_TEST);
	}

	@Test
	void creerLieuTravailAvecUnCodeExistantRenvoie409() {
		assertThat(mvc.post().uri("/api/admin/lieux").with(admin()).contentType(MediaType.APPLICATION_JSON).content("""
				{ "code": "teletravail", "libelle": "Doublon", "ordre": 1 }
				""")).hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.detail")
			.asString()
			.contains("teletravail");
	}

	@ParameterizedTest
	@ValueSource(strings = { """
			{ "code": "Agence-Test", "libelle": "Majuscules", "ordre": 1 }
			""", """
			{ "code": "agence test", "libelle": "Espace", "ordre": 1 }
			""", """
			{ "code": "agence-test", "libelle": "", "ordre": 1 }
			""", """
			{ "code": "agence-test", "libelle": "Ordre absent" }
			""", """
			{ "code": "agence-test", "libelle": "Ordre négatif", "ordre": -1 }
			""" })
	void creerLieuTravailInvalideRenvoie400(String corps) {
		assertThat(
				mvc.post().uri("/api/admin/lieux").with(admin()).contentType(MediaType.APPLICATION_JSON).content(corps))
			.hasStatus(HttpStatus.BAD_REQUEST);

		assertThat(lieuRepository.existsById(LIEU_TEST)).isFalse();
	}

	@Test
	void modifierLieuTravailAccepteUnLibelleLibre() {
		creerLieuDeTest();

		assertThat(mvc.put()
			.uri("/api/admin/lieux/{code}", LIEU_TEST)
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{ "libelle": "Delia Rennes (61, Rue Jean Guéhenno)", "ordre": 42 }
					""")).hasStatus(HttpStatus.OK).bodyJson().isLenientlyEqualTo("""
					{ "code": "agence-test", "libelle": "Delia Rennes (61, Rue Jean Guéhenno)", "ordre": 42 }
					""");

		assertThat(lieuRepository.findById(LIEU_TEST)).hasValueSatisfying(lieu -> {
			assertThat(lieu.getLibelle()).isEqualTo("Delia Rennes (61, Rue Jean Guéhenno)");
			assertThat(lieu.getOrdre()).isEqualTo(42);
		});
	}

	@Test
	void modifierLieuTravailInconnuRenvoie404() {
		assertThat(mvc.put()
			.uri("/api/admin/lieux/{code}", "lieu-inconnu")
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{ "libelle": "Peu importe", "ordre": 1 }
					""")).hasStatus(HttpStatus.NOT_FOUND);
	}

	@Test
	void supprimerLieuTravailRenvoie204EtLeSupprime() {
		creerLieuDeTest();

		assertThat(mvc.delete().uri("/api/admin/lieux/{code}", LIEU_TEST).with(admin()))
			.hasStatus(HttpStatus.NO_CONTENT);

		assertThat(lieuRepository.existsById(LIEU_TEST)).isFalse();
	}

	@Test
	void supprimerLieuSystemeRenvoie409() {
		assertThat(mvc.delete().uri("/api/admin/lieux/{code}", "conges-ferie").with(admin()))
			.hasStatus(HttpStatus.CONFLICT)
			.bodyJson()
			.extractingPath("$.detail")
			.asString()
			.contains("conges-ferie");

		assertThat(lieuRepository.existsById("conges-ferie")).isTrue();
	}

	@Test
	void supprimerLieuUtiliseRenvoie409() {
		creerLieuDeTest();
		assertThat(mvc.put()
			.uri("/api/me/distances/{lieuCode}", LIEU_TEST)
			.with(utilisateur("alice"))
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
					{ "distanceKm": 12 }
					""")).hasStatus(HttpStatus.OK);

		assertThat(mvc.delete().uri("/api/admin/lieux/{code}", LIEU_TEST).with(admin())).hasStatus(HttpStatus.CONFLICT);

		assertThat(lieuRepository.existsById(LIEU_TEST)).isTrue();
	}

	@Test
	void creerLieuTravailSansRoleAdminRenvoie403() {
		assertThat(mvc.post()
			.uri("/api/admin/lieux")
			.with(utilisateur("alice"))
			.contentType(MediaType.APPLICATION_JSON)
			.content(CREATION_LIEU_TEST)).hasStatus(HttpStatus.FORBIDDEN);

		assertThat(lieuRepository.existsById(LIEU_TEST)).isFalse();
	}

	/** Crée agence-test par l'API, comme le ferait un administrateur. */
	private void creerLieuDeTest() {
		assertThat(mvc.post()
			.uri("/api/admin/lieux")
			.with(admin())
			.contentType(MediaType.APPLICATION_JSON)
			.content(CREATION_LIEU_TEST)).hasStatus(HttpStatus.CREATED);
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
