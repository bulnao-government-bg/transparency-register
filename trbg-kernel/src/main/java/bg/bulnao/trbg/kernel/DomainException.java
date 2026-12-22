package bg.bulnao.trbg.kernel;

/**
 * Базово изключение за нарушения на бизнес правила по ЗППИ/Наредбата.
 * Не се използва за технически грешки (тях носят инфраструктурните адаптери).
 */
public class DomainException extends RuntimeException {

    public DomainException(String message) {
        super(message);
    }

    public DomainException(String message, Throwable cause) {
        super(message, cause);
    }
}
