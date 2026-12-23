package bg.bulnao.trbg.m02.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.*;
import bg.bulnao.trbg.m01.port.in.FindRegistryRecord;
import bg.bulnao.trbg.m02.port.in.GenerateDeclarationPreview;
import bg.bulnao.trbg.m02.port.in.GetSigningRequirement;
import bg.bulnao.trbg.m02.port.in.ListDeclarationDocuments;
import bg.bulnao.trbg.m02.port.in.SubmitDeclaration;
import bg.bulnao.trbg.m08.adapter.in.security.TrbgUserDetails;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DeclarationControllerTest {

    private static final String OWNER_EGN = "9005171234";
    private static final String STRANGER_EGN = "8503229879";

    private final SubmitDeclaration submitDeclaration = mock(SubmitDeclaration.class);
    private final FindRegistryRecord findRegistryRecord = mock(FindRegistryRecord.class);
    private final DeclarationController controller = new DeclarationController(submitDeclaration, findRegistryRecord,
            mock(ListDeclarationDocuments.class), mock(GenerateDeclarationPreview.class),
            mock(GetSigningRequirement.class));

    private final UUID creator = UUID.randomUUID();
    private final RegistryRecord record = RegistryRecord.restore(RegistryIdentifier.generate(),
            EntryType.NATURAL_PERSON,
            new NaturalPersonParticulars(new Person("EGN", OWNER_EGN, "Иван", Optional.empty(), "Иванов"),
                    "ivan@example.bg", "+359888000000", Optional.empty()),
            null, List.of("09"), List.of("1400"),
            List.of(new DraftActReference("OTHER", Optional.empty(), Optional.empty(), "н/п")),
            RegistrationStatus.DRAFT, null, null, creator, null);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void a_stranger_cannot_submit_a_declaration_for_someone_elses_record() {
        signIn(UUID.randomUUID(), STRANGER_EGN);

        assertThatThrownBy(this::submit).isInstanceOf(DomainException.class)
                .hasMessage("Нямате права върху тази партида.");

        verifyNoInteractions(submitDeclaration);
    }

    @Test
    void the_creating_account_and_the_person_in_the_record_can_submit() {
        when(submitDeclaration.submit(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(SubmitDeclaration.Outcome.rejected("x"));

        signIn(creator, STRANGER_EGN);
        submit();
        signIn(UUID.randomUUID(), OWNER_EGN);
        submit();

        verify(submitDeclaration, times(2)).submit(any(), any(), any(), any(), any(), any(), any(), any(), any());
    }

    private void submit() {
        when(findRegistryRecord.findById(record.id())).thenReturn(Optional.of(record));
        controller.submit(record.id().asUuid().toString(), new DeclarationController.SubmitDeclarationRequest(
                // ArrayList като от Jackson: List.of(...).contains(null) хвърля NPE
                new ArrayList<>(List.of(new DeclarationController.SignedDeclarationDto(OWNER_EGN, "JVBERi0="))),
                "JVBERi0=", null));
    }

    private static void signIn(UUID accountId, String egn) {
        TrbgUserDetails user = mock(TrbgUserDetails.class);
        when(user.accountId()).thenReturn(accountId);
        when(user.personIdentifier()).thenReturn(egn);
        when(user.actor()).thenReturn(new Actor.Person(egn, Actor.Role.INTEREST_REPRESENTATIVE));
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
    }
}
