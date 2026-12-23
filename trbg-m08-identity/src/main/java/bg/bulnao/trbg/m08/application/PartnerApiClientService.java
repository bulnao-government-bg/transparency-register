package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.domain.PartnerApiClient;
import bg.bulnao.trbg.m08.domain.event.PartnerClientActivated;
import bg.bulnao.trbg.m08.domain.event.PartnerClientDeactivated;
import bg.bulnao.trbg.m08.domain.event.PartnerClientProvisioned;
import bg.bulnao.trbg.m08.domain.event.PartnerSecretRotated;
import bg.bulnao.trbg.m08.port.in.AuthenticatePartnerClient;
import bg.bulnao.trbg.m08.port.in.ManagePartnerApiClient;
import bg.bulnao.trbg.m08.port.out.PartnerApiClientRepository;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PartnerApiClientService implements ManagePartnerApiClient, AuthenticatePartnerClient {

    private final PartnerApiClientRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final AppendJournalEntry journal;

    public PartnerApiClientService(PartnerApiClientRepository repository, PasswordEncoder passwordEncoder,
                                    AppendJournalEntry journal) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.journal = journal;
    }

    @Override
    public Optional<PartnerApiClient> findForInstitution(String authorityBodyCode) {
        return repository.findByAuthorityBodyCode(authorityBodyCode);
    }

    @Override
    public List<PartnerApiClient> findAll() {
        return repository.findAll();
    }

    @Override
    @Transactional
    public IssuedCredentials create(String authorityBodyCode, String createdBy, Actor actor) {
        if (repository.findByAuthorityBodyCode(authorityBodyCode).isPresent()) {
            throw alreadyExists();
        }
        String secret = PartnerApiClient.generateSecret();
        PartnerApiClient client = PartnerApiClient.provision(authorityBodyCode, passwordEncoder.encode(secret),
                createdBy, Instant.now());
        try {
            repository.save(client);
        } catch (DataIntegrityViolationException raced) {
            // Едновременно създаване спечели гонката за authority_body_code UNIQUE — 400, не 500.
            throw alreadyExists();
        }
        journalClientEvent(new PartnerClientProvisioned(UUID.randomUUID(), RegistryIdentifier.of(client.id()),
                Instant.now(), actor), client);
        return new IssuedCredentials(client.clientId(), secret, authorityBodyCode, client.secretRotatedAt());
    }

    private static DomainException alreadyExists() {
        return new DomainException("Институцията вече има партньорски API клиент. Ротирайте тайната, ако е нужно.");
    }

    @Override
    @Transactional
    public IssuedCredentials rotateSecret(String authorityBodyCode, Actor actor) {
        PartnerApiClient client = require(authorityBodyCode);
        String secret = PartnerApiClient.generateSecret();
        PartnerApiClient rotated = client.withRotatedSecret(passwordEncoder.encode(secret), Instant.now());
        repository.save(rotated);
        journalClientEvent(new PartnerSecretRotated(UUID.randomUUID(), RegistryIdentifier.of(rotated.id()),
                Instant.now(), actor), rotated);
        return new IssuedCredentials(rotated.clientId(), secret, authorityBodyCode, rotated.secretRotatedAt());
    }

    @Override
    @Transactional
    public PartnerApiClient setActive(String authorityBodyCode, boolean active, Actor actor) {
        PartnerApiClient saved = repository.save(require(authorityBodyCode).withActive(active));
        journalClientEvent(active
                ? new PartnerClientActivated(UUID.randomUUID(), RegistryIdentifier.of(saved.id()), Instant.now(), actor)
                : new PartnerClientDeactivated(UUID.randomUUID(), RegistryIdentifier.of(saved.id()), Instant.now(), actor),
                saved);
        return saved;
    }

    @Override
    @Transactional
    public PartnerApiClient deactivateByClientId(String clientId, Actor actor) {
        PartnerApiClient client = repository.findByClientId(clientId)
                .orElseThrow(() -> new DomainException("Няма партньорски клиент с този идентификатор."));
        // Институцията може да активира клиента отново, затова тайната се подменя с неизвестна никому:
        // старата (може би изтекла) вече не важи и за нов достъп е нужна ротация.
        PartnerApiClient saved = repository.save(client
                .withRotatedSecret(passwordEncoder.encode(PartnerApiClient.generateSecret()), Instant.now())
                .withActive(false));
        journalClientEvent(new PartnerClientDeactivated(UUID.randomUUID(), RegistryIdentifier.of(saved.id()),
                Instant.now(), actor), saved);
        return saved;
    }

    /** Одитен запис за действие върху partner API клиент — никога не носи тайната
     * (виж код ревюто от 2026-09-05: този модул преди изобщо не пишеше в M12). */
    private void journalClientEvent(bg.bulnao.trbg.kernel.DomainEvent event, PartnerApiClient client) {
        journal.append(event, PayloadJson.serialize(new PartnerClientPayload(
                client.clientId(), client.authorityBodyCode(), client.active())));
    }

    private record PartnerClientPayload(String clientId, String authorityBodyCode, boolean active) {
    }

    @Override
    @Transactional
    public Optional<String> authenticate(String clientId, String clientSecret) {
        // Прочетеното копие остарява по време на бавната bcrypt проверка — затова не се записва
        // обратно цялото; целевият UPDATE пипа само last_used_at и отказва, ако ключът вече е друг.
        // Приближение на "последно използван": маркира се при издаване на токен, не при всяка заявка.
        return repository.findByClientId(clientId)
                .filter(PartnerApiClient::active)
                .filter(c -> passwordEncoder.matches(clientSecret, c.secretHash()))
                .filter(c -> repository.recordUsage(c.id(), c.secretHash(), Instant.now()))
                .map(PartnerApiClient::authorityBodyCode);
    }

    private PartnerApiClient require(String authorityBodyCode) {
        return repository.findByAuthorityBodyCode(authorityBodyCode)
                .orElseThrow(() -> new DomainException("Институцията няма създаден партньорски API клиент."));
    }
}
