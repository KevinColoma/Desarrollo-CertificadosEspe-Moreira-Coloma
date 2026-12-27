/**
 * Archivo: PdfDigitalSignatureService.java. Modulo: certificados.
 * Sella PDF en memoria con firma CMS detached (PKCS#7) usando la clave privada del firmante.
 * Firma invisible en la ultima pagina; el sello visual del documento no cambia.
 */
package ec.edu.espe.sigi.certificates.core.service.certificates;

import ec.edu.espe.sigi.certificates.core.exception.PdfGenerationException;
import ec.edu.espe.sigi.certificates.core.model.certificates.SigningIdentity;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.PDSignature;
import org.apache.pdfbox.pdmodel.interactive.digitalsignature.SignatureOptions;
import org.bouncycastle.asn1.ASN1Encoding;
import org.bouncycastle.asn1.DERSet;
import org.bouncycastle.asn1.cms.Attribute;
import org.bouncycastle.asn1.cms.CMSAttributes;
import org.bouncycastle.asn1.cms.Time;
import org.bouncycastle.cert.jcajce.JcaCertStore;
import org.bouncycastle.cms.CMSProcessableByteArray;
import org.bouncycastle.cms.CMSSignedData;
import org.bouncycastle.cms.CMSSignedDataGenerator;
import org.bouncycastle.cms.DefaultSignedAttributeTableGenerator;
import org.bouncycastle.cms.SignerInformation;
import org.bouncycastle.cms.SignerInformationVerifier;
import org.bouncycastle.cms.jcajce.JcaSignerInfoGeneratorBuilder;
import org.bouncycastle.cms.jcajce.JcaSimpleSignerInfoVerifierBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.DigestCalculatorProvider;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import org.bouncycastle.operator.jcajce.JcaDigestCalculatorProviderBuilder;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.Hashtable;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

@Service
public class PdfDigitalSignatureService {

    private static final int PREFERRED_SIGNATURE_SIZE = 8192;
    private static final ZoneId ZONE = ZoneId.of("America/Guayaquil");
    private static final String REASON = "Certificado de participación en investigación";
    private static final String LOCATION = "Sangolquí, Ecuador";
    private static final BouncyCastleProvider PROVIDER = new BouncyCastleProvider();

    public byte[] sign(byte[] pdf, SigningIdentity identity, Instant signedAt) {
        if (pdf == null || pdf.length == 0 || identity == null || signedAt == null) {
            throw new PdfGenerationException();
        }
        try (PDDocument document = Loader.loadPDF(pdf)) {
            if (document.getNumberOfPages() < 1 || !document.getSignatureDictionaries().isEmpty()) {
                throw new PdfGenerationException();
            }
            PDSignature signature = signature(identity, signedAt);
            SignatureOptions options = new SignatureOptions();
            options.setPreferredSignatureSize(PREFERRED_SIGNATURE_SIZE);
            options.setPage(document.getNumberOfPages() - 1);
            document.addSignature(signature, content -> cmsSignature(content, identity, signedAt), options);
            ByteArrayOutputStream output = new ByteArrayOutputStream(
                    pdf.length + PREFERRED_SIGNATURE_SIZE * 3);
            document.saveIncremental(output);
            byte[] signed = output.toByteArray();
            verify(signed, identity);
            return signed;
        } catch (PdfGenerationException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new PdfGenerationException();
        }
    }

    private static PDSignature signature(SigningIdentity identity, Instant signedAt) {
        PDSignature signature = new PDSignature();
        signature.setFilter(PDSignature.FILTER_ADOBE_PPKLITE);
        signature.setSubFilter(PDSignature.SUBFILTER_ADBE_PKCS7_DETACHED);
        signature.setName(identity.holder());
        signature.setReason(REASON);
        signature.setLocation(LOCATION);
        signature.setSignDate(GregorianCalendar.from(signedAt.atZone(ZONE)));
        return signature;
    }

    private static byte[] cmsSignature(InputStream content, SigningIdentity identity, Instant signedAt)
            throws IOException {
        try {
            ContentSigner signer = new JcaContentSignerBuilder(identity.signatureAlgorithm())
                    .setProvider(PROVIDER)
                    .build(identity.privateKey());
            DigestCalculatorProvider digests = new JcaDigestCalculatorProviderBuilder()
                    .setProvider(PROVIDER)
                    .build();
            CMSSignedDataGenerator generator = new CMSSignedDataGenerator();
            generator.addSignerInfoGenerator(new JcaSignerInfoGeneratorBuilder(digests)
                    .setSignedAttributeGenerator(signedAttributes(signedAt))
                    .build(signer, identity.chain().get(0)));
            generator.addCertificates(new JcaCertStore(identity.chain()));
            CMSSignedData signed = generator.generate(
                    new CMSProcessableByteArray(content.readAllBytes()), false);
            return signed.getEncoded(ASN1Encoding.DER);
        } catch (Exception failure) {
            throw new IOException("Electronic signature generation failed.", failure);
        }
    }

    // Conserva los atributos CMS obligatorios y alinea signingTime con la fecha de firma del PDF.
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static DefaultSignedAttributeTableGenerator signedAttributes(Instant signedAt) {
        return new DefaultSignedAttributeTableGenerator() {
            @Override
            protected Hashtable createStandardAttributeTable(Map parameters) {
                Hashtable table = super.createStandardAttributeTable(parameters);
                table.put(CMSAttributes.signingTime, new Attribute(CMSAttributes.signingTime,
                        new DERSet(new Time(Date.from(signedAt)))));
                return table;
            }
        };
    }

    private static void verify(byte[] signedPdf, SigningIdentity identity) throws IOException {
        try (PDDocument document = Loader.loadPDF(signedPdf)) {
            List<PDSignature> signatures = document.getSignatureDictionaries();
            if (signatures.size() != 1) {
                throw new PdfGenerationException();
            }
            PDSignature signature = signatures.get(0);
            byte[] contents = trimPadding(signature.getContents(signedPdf));
            byte[] signedContent = signature.getSignedContent(signedPdf);
            if (contents.length == 0 || signedContent == null || signedContent.length == 0) {
                throw new PdfGenerationException();
            }
            CMSSignedData cms = new CMSSignedData(new CMSProcessableByteArray(signedContent), contents);
            Iterator<SignerInformation> signers = cms.getSignerInfos().getSigners().iterator();
            if (!signers.hasNext()) {
                throw new PdfGenerationException();
            }
            SignerInformationVerifier verifier = new JcaSimpleSignerInfoVerifierBuilder()
                    .setProvider(PROVIDER)
                    .build(identity.chain().get(0));
            if (!signers.next().verify(verifier)) {
                throw new PdfGenerationException();
            }
        } catch (PdfGenerationException failure) {
            throw failure;
        } catch (Exception failure) {
            throw new PdfGenerationException();
        }
    }

    // El /Contents reserva espacio con relleno cero; el largo DER indica donde termina el CMS.
    private static byte[] trimPadding(byte[] contents) {
        if (contents == null || contents.length < 2 || (contents[0] & 0xFF) != 0x30) {
            throw new PdfGenerationException();
        }
        int lengthByte = contents[1] & 0xFF;
        int header = 2;
        long body;
        if ((lengthByte & 0x80) == 0) {
            body = lengthByte;
        } else {
            int count = lengthByte & 0x7F;
            if (count == 0 || count > 4 || contents.length < 2 + count) {
                throw new PdfGenerationException();
            }
            body = 0;
            for (int index = 0; index < count; index++) {
                body = (body << 8) | (contents[2 + index] & 0xFF);
            }
            header += count;
        }
        long total = header + body;
        if (total <= 0 || total > contents.length) {
            throw new PdfGenerationException();
        }
        return Arrays.copyOf(contents, (int) total);
    }
}
