package bg.bulnao.trbg.config;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m08.port.out.SignupDecisionNotifierPort;
import bg.bulnao.trbg.m10.domain.NotificationChannel;
import bg.bulnao.trbg.m10.port.in.SendNotification;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Реализация на М08 {@link SignupDecisionNotifierPort}, закачена тук вместо в М08, за да НЕ
 * създаде кръгова зависимост М08↔М10 (М10 вече зависи от М08, за {@code CurrentActor}) —
 * trbg-app е единственият модул, който вече зависи и от двата. Виж {@link RegistryRecordAccessAdapter}
 * за огледалния случай М01↔М10. Текстовете са шаблони в М10
 * ({@code INSTITUTION_ADMIN_REJECTED} — V49, {@code INSTITUTION_ADMIN_APPROVED} — V51).
 */
@Component
class SignupDecisionNotifierAdapter implements SignupDecisionNotifierPort {

    private final SendNotification sendNotification;
    private final ReadNomenclature readNomenclature;
    private final String publicBaseUrl;

    SignupDecisionNotifierAdapter(SendNotification sendNotification, ReadNomenclature readNomenclature,
                                  @Value("${trbg.public.base-url}") String publicBaseUrl) {
        this.sendNotification = sendNotification;
        this.readNomenclature = readNomenclature;
        this.publicBaseUrl = publicBaseUrl;
    }

    @Override
    public void notifyRejected(String email, String fullName, String reason, Actor actor) {
        sendNotification.sendUsingTemplate(Optional.empty(), NotificationChannel.EMAIL, Optional.of(email),
                "INSTITUTION_ADMIN_REJECTED",
                Map.of("fullName", Objects.toString(fullName, ""), "reason", Objects.toString(reason, "")), actor);
    }

    @Override
    public void notifyInstitutionAdminApproved(String email, String fullName, String authorityBodyCode, Actor actor) {
        sendNotification.sendUsingTemplate(Optional.empty(), NotificationChannel.EMAIL, Optional.of(email),
                "INSTITUTION_ADMIN_APPROVED",
                Map.of("fullName", Objects.toString(fullName, ""),
                        "institution", institutionName(authorityBodyCode),
                        "accountUrl", publicBaseUrl + "/account"), actor);
    }

    /** Наименованието от номенклатурата; при липса (изтеглена стойност) — самият код. */
    private String institutionName(String code) {
        if (code == null) {
            return "";
        }
        return readNomenclature.activeOn(NomenclatureType.AREAOFINTEREST, LocalDate.now(ZoneId.of("Europe/Sofia")))
                .stream().filter(v -> code.equals(v.code())).map(NomenclatureValue::name).findFirst().orElse(code);
    }
}
