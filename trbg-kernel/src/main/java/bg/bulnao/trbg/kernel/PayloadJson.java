package bg.bulnao.trbg.kernel;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jdk8.Jdk8Module;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Единна сериализация на journal payload-и (чл. 12, ал. 3 НОИИСРЕАУ: "пълно състояние
 * на обстоятелствата към момента"). Всички модули сериализират през тук, за да няма
 * ръчно сглобяван JSON (крехко и грешкоопасно) на различни места в кода.
 *
 * <p>{@link Jdk8Module} е задължителен — без него Jackson сериализира
 * {@code java.util.Optional} полета (напр. {@code Optional<Integer>} в
 * {@code NaturalPersonParticulars}) чрез reflection върху вътрешната му
 * структура вместо през стойността, което дава грешен/празен JSON. Открито
 * при добавяне на повече {@code Optional} полета в М01 обстоятелствата.
 */
public final class PayloadJson {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .registerModule(new Jdk8Module())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private PayloadJson() {
    }

    public static String serialize(Object payload) {
        try {
            return MAPPER.writeValueAsString(payload);
        } catch (Exception e) {
            throw new DomainException("Неуспешна сериализация на journal payload: " + payload.getClass(), e);
        }
    }

    /** Като {@link #serialize}, но датите са ISO низове (за публикуваните данни — както CSV и REST API). */
    public static String serializeWithIsoDates(Object payload) {
        try {
            return MAPPER.writer().without(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).writeValueAsString(payload);
        } catch (Exception e) {
            throw new DomainException("Неуспешна сериализация: " + payload.getClass(), e);
        }
    }

    public static <T> T deserialize(String json, Class<T> type) {
        try {
            return MAPPER.readValue(json, type);
        } catch (Exception e) {
            throw new DomainException("Неуспешна десериализация на journal payload към " + type, e);
        }
    }
}
