/**
 * Archivo: LocalSecuritySeederTest.java. Modulo: certificados.
 * Pruebas del sembrado local: imagen de firma, admin inicial y cuentas demo.
 */
package ec.edu.espe.sigi.certificates.security;

import ec.edu.espe.sigi.certificates.core.dto.admin.SignerDTO;
import ec.edu.espe.sigi.certificates.core.exception.BusinessException;
import ec.edu.espe.sigi.certificates.core.repository.administration.SignerRepository;
import ec.edu.espe.sigi.certificates.core.repository.identity.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LocalSecuritySeederTest {

    @Mock
    private SignerRepository signers;
    @Mock
    private UserAccountRepository accounts;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private LocalAuthService authService;

    private static SignerDTO.Active signer(byte[] image) {
        return new SignerDTO.Active(1L, 7606L, "Patricia Cevallos", "Directora",
                LocalDate.of(2026, 1, 1), "image/png", image);
    }

    @Test
    void runLoadsSignatureAssetAndCreatesAdminAccount() {
        when(signers.findActive()).thenReturn(Optional.of(signer(new byte[10])));
        when(accounts.usernameExists("admin", null)).thenReturn(false);
        when(jdbc.queryForList(anyString(), eq(Long.class), any(Object[].class))).thenReturn(List.of(7606L));
        when(passwordEncoder.encode("Admin123*")).thenReturn("hash");
        var seeder = new LocalSecuritySeeder(signers, accounts, jdbc, passwordEncoder, authService,
                false, "Admin123*", null);

        seeder.run(null);

        verify(signers).updateActiveImage(any(byte[].class));
        verify(accounts).create(any());
        verify(jdbc).update(anyString(), eq(7606L), eq("SUPERADMIN"), eq(7606L));
        verify(authService).validateNewPassword("Admin123*", "admin");
    }

    @Test
    void runSkipsSignatureWhenPresentAndSeedsDemoAccounts() {
        when(signers.findActive()).thenReturn(Optional.of(signer(new byte[200])));
        when(accounts.usernameExists("admin", null)).thenReturn(true);
        when(accounts.usernameExists(org.mockito.ArgumentMatchers.argThat(name -> !"admin".equals(name)), isNull()))
                .thenReturn(false);
        when(jdbc.queryForList(anyString(), eq(Long.class), any(Object[].class))).thenReturn(List.of(7505L));
        var seeder = new LocalSecuritySeeder(signers, accounts, jdbc, passwordEncoder, authService,
                true, "Admin123*", "Demo123*");

        seeder.run(null);

        verify(signers, never()).updateActiveImage(any(byte[].class));
        verify(accounts, times(6)).create(any());
    }

    @Test
    void runRejectsMissingSeedPasswords() {
        when(signers.findActive()).thenReturn(Optional.empty());
        when(accounts.usernameExists("admin", null)).thenReturn(false);
        var noAdminPassword = new LocalSecuritySeeder(signers, accounts, jdbc, passwordEncoder, authService,
                false, " ", "");
        assertThrows(IllegalStateException.class, () -> noAdminPassword.run(null));

        when(accounts.usernameExists("admin", null)).thenReturn(true);
        var noDemoPassword = new LocalSecuritySeeder(signers, accounts, jdbc, passwordEncoder, authService,
                true, "Admin123*", " ");
        assertThrows(IllegalStateException.class, () -> noDemoPassword.run(null));
    }

    @Test
    void runSkipsAccountWhenSeedPersonIsMissing() {
        when(signers.findActive()).thenReturn(Optional.empty());
        when(accounts.usernameExists("admin", null)).thenReturn(false);
        when(jdbc.queryForList(anyString(), eq(Long.class), any(Object[].class))).thenReturn(List.of());
        var seeder = new LocalSecuritySeeder(signers, accounts, jdbc, passwordEncoder, authService,
                false, "Admin123*", null);

        seeder.run(null);

        verify(accounts, never()).create(any());
    }

    @Test
    void runWrapsPasswordPolicyFailures() {
        when(signers.findActive()).thenReturn(Optional.empty());
        when(accounts.usernameExists("admin", null)).thenReturn(false);
        when(jdbc.queryForList(anyString(), eq(Long.class), any(Object[].class))).thenReturn(List.of(7606L));
        doThrow(new BusinessException("débil")).when(authService).validateNewPassword(anyString(), anyString());
        var seeder = new LocalSecuritySeeder(signers, accounts, jdbc, passwordEncoder, authService,
                false, "Admin123*", null);

        assertThrows(IllegalStateException.class, () -> seeder.run(null));
    }

    @Test
    void ensureAccountSkipsExistingUsernameWithoutCreatingDuplicates() {
        when(signers.findActive()).thenReturn(Optional.empty());
        when(accounts.usernameExists("admin", null)).thenReturn(false, true);
        var seeder = new LocalSecuritySeeder(signers, accounts, jdbc, passwordEncoder, authService,
                false, "Admin123*", null);

        seeder.run(null);

        verify(accounts, never()).create(any());
    }

}
