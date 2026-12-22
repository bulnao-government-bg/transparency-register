package bg.bulnao.trbg.m08.port.in;

import java.util.Optional;

/** Проверка на партньорски client_id + client_secret (за {@code POST /api/v1/partner/token}). */
public interface AuthenticatePartnerClient {

    /**
     * @return {@code authority_body_code} на клиента при съвпадение на тайната и активен клиент;
     *         {@link Optional#empty()} при непознат client_id, грешна тайна или деактивиран клиент
     *         (извикващият не бива да различава трите случая).
     */
    Optional<String> authenticate(String clientId, String clientSecret);
}
