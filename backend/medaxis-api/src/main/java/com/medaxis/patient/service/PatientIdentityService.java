package com.medaxis.patient.service;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.medaxis.patient.dto.PatientIdentityReplaceRequest;

@Service
public class PatientIdentityService {
    private static final int IV_LENGTH = 12;
    private static final int MAX_DOCUMENT_BYTES = 2 * 1024 * 1024;
    private static final List<String> ALLOWED_TYPES = List.of(
        "Aadhar Card", "Aadhaar Card", "Voter ID Card", "PAN Card", "Form 16", "Old MRN", "Company"
    );
    private final JdbcTemplate jdbc;
    private final String encodedKey;
    private final SecureRandom random = new SecureRandom();

    public PatientIdentityService(JdbcTemplate jdbc,
            @Value("${medaxis.security.identity-encryption-key:}") String encodedKey) {
        this.jdbc = jdbc;
        this.encodedKey = encodedKey;
    }

    @Transactional
    public List<IdentitySummary> replace(UUID patientId, PatientIdentityReplaceRequest request) {
        if (!jdbc.queryForList("SELECT id FROM patients WHERE id = ?", UUID.class, patientId).isEmpty()) {
            // Patient exists; continue.
        } else {
            throw new PatientNotFoundException(patientId);
        }
        List<PatientIdentityReplaceRequest.IdentityRecord> identities =
            request.identities() == null ? List.of() : request.identities();
        if (identities.size() > 10) throw new IllegalArgumentException("A patient can have at most 10 identity records.");
        jdbc.update("DELETE FROM patient_identity_documents WHERE patient_id = ?", patientId);
        List<IdentitySummary> saved = new ArrayList<>();
        for (var item : identities) {
            if (!ALLOWED_TYPES.contains(item.type())) throw new IllegalArgumentException("Unsupported identity type.");
            String number = item.number().trim();
            if (number.isEmpty()) throw new IllegalArgumentException("Identity number is required.");
            byte[] numberIv = new byte[IV_LENGTH]; random.nextBytes(numberIv);
            byte[] numberCipher = encrypt(number.getBytes(StandardCharsets.UTF_8), numberIv);
            byte[] documentCipher = null, documentIv = null;
            if (item.fileData() != null && !item.fileData().isBlank()) {
                byte[] raw = decodeDataUrl(item.fileData());
                if (raw.length > MAX_DOCUMENT_BYTES) throw new IllegalArgumentException("Identity document must be 2 MB or smaller.");
                documentIv = new byte[IV_LENGTH]; random.nextBytes(documentIv);
                documentCipher = encrypt(raw, documentIv);
            }
            UUID id = UUID.randomUUID();
            jdbc.update("""
                INSERT INTO patient_identity_documents
                (id,patient_id,identity_type,identity_number_cipher,identity_number_iv,identity_number_last4,
                 issuing_authority,document_file_name,document_content_type,document_cipher,document_iv)
                VALUES (?,?,?,?,?,?,?,?,?,?,?)
                """, id, patientId, item.type(), numberCipher, numberIv,
                number.substring(Math.max(0, number.length() - 4)), clean(item.authority()),
                clean(item.fileName()), clean(item.contentType()), documentCipher, documentIv);
            saved.add(new IdentitySummary(id, item.type(), "••••" + number.substring(Math.max(0, number.length() - 4)),
                clean(item.authority()), clean(item.fileName())));
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public List<IdentitySummary> list(UUID patientId) {
        if (!jdbc.queryForList("SELECT id FROM patients WHERE id = ?", UUID.class, patientId).isEmpty()) {
            return jdbc.query("""
                SELECT id,identity_type,identity_number_last4,issuing_authority,document_file_name
                FROM patient_identity_documents WHERE patient_id=? ORDER BY created_at
                """, (rs, n) -> new IdentitySummary(rs.getObject("id", UUID.class), rs.getString("identity_type"),
                    "••••" + rs.getString("identity_number_last4"), rs.getString("issuing_authority"),
                    rs.getString("document_file_name")), patientId);
        }
        throw new PatientNotFoundException(patientId);
    }

    private byte[] encrypt(byte[] plain, byte[] iv) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key(), new GCMParameterSpec(128, iv));
            return cipher.doFinal(plain);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to encrypt identity information.", ex);
        }
    }

    private SecretKeySpec key() {
        try {
            byte[] key = Base64.getDecoder().decode(encodedKey);
            if (key.length != 32) throw new IllegalStateException();
            return new SecretKeySpec(key, "AES");
        } catch (RuntimeException ex) {
            throw new IllegalStateException("Configure MEDAXIS_IDENTITY_ENCRYPTION_KEY as a Base64-encoded 32-byte key before storing identity information.");
        }
    }

    private byte[] decodeDataUrl(String value) {
        try {
            int comma = value.indexOf(',');
            String base64 = value.startsWith("data:") && comma >= 0 ? value.substring(comma + 1) : value;
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid identity document encoding.");
        }
    }

    private String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }

    public record IdentitySummary(UUID id, String type, String maskedNumber, String authority, String fileName) {}
}
