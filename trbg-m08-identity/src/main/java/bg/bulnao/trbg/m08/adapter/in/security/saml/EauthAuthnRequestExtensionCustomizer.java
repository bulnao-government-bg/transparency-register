package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.opensaml.core.xml.config.XMLObjectProviderRegistrySupport;
import org.opensaml.core.xml.schema.XSAny;
import org.opensaml.core.xml.schema.impl.XSAnyBuilder;
import org.opensaml.saml.saml2.core.AuthnRequest;
import org.opensaml.saml.saml2.core.Extensions;
import org.springframework.security.saml2.provider.service.web.authentication.OpenSaml5AuthenticationRequestResolver.AuthnRequestContext;

import java.util.function.Consumer;

/**
 * еАвт изисква задължително собствено SAML разширение върху всеки AuthnRequest (виж
 * "e-Avt2.0_Integration_SP_v1.4.docx" т. 3.1 + приложената схема bg-egov-eauthentication-2.0.xsd,
 * пример в SAML_AuthnRequest.xml):
 *
 * <pre>{@code
 * <saml2p:Extensions>
 *   <egovbga:RequestedService xmlns:egovbga="urn:bg:egov:eauth:2.0:saml:ext">
 *     <egovbga:Service>...</egovbga:Service>
 *     <egovbga:Provider>...</egovbga:Provider>
 *     <egovbga:LevelOfAssurance>LOW|SUBSTANTIAL|HIGH</egovbga:LevelOfAssurance>
 *   </egovbga:RequestedService>
 * </saml2p:Extensions>
 * }</pre>
 *
 * Namespace-ът {@code urn:bg:egov:eauth:2.0:saml:ext} не е част от OpenSAML вградения обектен
 * модел — построяваме елементите като общи {@link XSAny} възли вместо типизирани SAML обекти.
 */
class EauthAuthnRequestExtensionCustomizer implements Consumer<AuthnRequestContext> {

    private static final String EXT_NAMESPACE = "urn:bg:egov:eauth:2.0:saml:ext";
    private static final String EXT_PREFIX = "egovbga";

    private final EauthProperties.EnvironmentConfig env;

    EauthAuthnRequestExtensionCustomizer(EauthProperties.EnvironmentConfig env) {
        this.env = env;
    }

    @Override
    @SuppressWarnings("unchecked")
    public void accept(AuthnRequestContext context) {
        AuthnRequest authnRequest = context.getAuthnRequest();
        // Всеки вход иска ново удостоверяване при еАвт — иначе след изход/затворен браузър еАвт може
        // тихо да върне потребителя със собствената си SSO сесия, без да се ауторизира наново.
        authnRequest.setForceAuthn(true);
        XSAnyBuilder anyBuilder = (XSAnyBuilder) XMLObjectProviderRegistrySupport.getBuilderFactory()
                .getBuilder(XSAny.TYPE_NAME);

        XSAny requestedService = element(anyBuilder, "RequestedService");
        requestedService.getUnknownXMLObjects().add(textElement(anyBuilder, "Service", env.serviceOid()));
        requestedService.getUnknownXMLObjects().add(textElement(anyBuilder, "Provider", env.providerOid()));
        requestedService.getUnknownXMLObjects().add(textElement(anyBuilder, "LevelOfAssurance", env.levelOfAssurance()));

        Extensions extensions = authnRequest.getExtensions();
        if (extensions == null) {
            extensions = (Extensions) XMLObjectProviderRegistrySupport.getBuilderFactory()
                    .getBuilder(Extensions.DEFAULT_ELEMENT_NAME)
                    .buildObject(Extensions.DEFAULT_ELEMENT_NAME);
            authnRequest.setExtensions(extensions);
        }
        extensions.getUnknownXMLObjects().add(requestedService);
    }

    private static XSAny element(XSAnyBuilder builder, String localName) {
        return builder.buildObject(EXT_NAMESPACE, localName, EXT_PREFIX);
    }

    private static XSAny textElement(XSAnyBuilder builder, String localName, String text) {
        XSAny element = element(builder, localName);
        element.setTextContent(text);
        return element;
    }
}
