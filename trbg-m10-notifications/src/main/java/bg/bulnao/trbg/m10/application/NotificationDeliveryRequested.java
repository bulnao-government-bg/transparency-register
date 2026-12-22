package bg.bulnao.trbg.m10.application;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

/** Вътрешно Spring събитие: записано PENDING уведомление чака доставка след commit. */
record NotificationDeliveryRequested(RegistryIdentifier notificationId) {
}
