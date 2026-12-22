package bg.bulnao.trbg.m08.adapter.in.web;

/**
 * Отговор след успешен вход — носи сесийния JWT + основните данни за потребителя,
 * които фронтендите пазят (виж AuthContext.jsx в двата фронтенда). Общ за eAuth
 * входа ({@code AuthController}) и служебния вход с сертификат / break-glass
 * ({@code bg.bulnao.trbg.backoffice} в trbg-app).
 */
public record LoginResponse(String token, String username, String role, String authorityBodyCode, String fullName) {
}
