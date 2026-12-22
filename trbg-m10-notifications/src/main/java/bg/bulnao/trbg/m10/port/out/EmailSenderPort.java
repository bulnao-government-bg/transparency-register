package bg.bulnao.trbg.m10.port.out;

/** Изходен порт за доставка по е-поща. Хвърля изключение при неуспех — приложният слой я поглъща. */
public interface EmailSenderPort {

    void send(String toAddress, String subject, String body);
}
