package ec.edu.espe.sigi.certificates.core.service.administration;

/** Puerto sin bean por defecto; solo el host H2 provee estas capacidades. */
public interface ExternalReviewAccess {
    String REVIEW = "REVIEW_ASSIGNED_EXTERNAL_REQUEST";
    String DOWNLOAD = "DOWNLOAD_ASSIGNED_EXTERNAL_CERTIFICATE";
    long requireReviewer();
    long requireDownloader();
}
