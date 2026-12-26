-- Archivo: V3__seed_plantilla.sql. Modulo: certificados.
-- Plantilla base de certificado tomada de research-demo-v6.html (tokens: content, footerNotice, identifier, density).
INSERT INTO PLANTILLA_CERTIFICADO (CODIGO, NOMBRE, VERSION, CONTENIDO_HTML, ESTADO)
VALUES ('CERTIFICADO_INVESTIGACION', 'Certificado de participación en investigación', 'v6',
TO_CLOB('<!-- Archivo: research-demo-v6.html. Modulo: certificados.
     Plantilla de demostracion con certificacion textual y tabla ejecutiva de registros.
     Los activos institucionales se limitan a la propuesta academica autorizada; sin
     validez institucional ni firma electronica criptografica. -->
<html lang="es">
<head>
  <meta charset="utf-8" />
  <meta http-equiv="Content-Security-Policy" content="default-src ''none''; img-src sigi-preview:; style-src ''unsafe-inline''; base-uri ''none''; form-action ''none''" />
  <title>Certificado de participación en investigación — demostración</title>
  <style>
    @page { size: A4; margin: 10mm 14mm 19mm; background-image: url(''sigi-preview:background'');
      background-repeat: no-repeat; background-position: center; background-size: cover;
      @bottom-center { content: element(certificate-footer); vertical-align: middle; } }
    body { font: 9pt TechnicalSans, sans-serif; color: #162019; line-height: 1.35; margin: 0; }
    main, footer { display: block; }
    table { width: 100%; border-collapse: collapse; }
    .header { border: 0.6pt solid #6d8874; font-size: 8pt; line-height: 1.3; }
    .header td { vertical-align: middle; padding: 3pt; text-align: center; }
    .logo { width: 27%; border-right: 0.6pt solid #6d8874; }
    .logo img { width: 36mm; height: auto; }
    .unit { width: 28%; border-left: 0.6pt solid #6d8874; }
    .crest { text-align: center; margin: 3mm 0 1mm; }
    .crest img { width: 19mm; height: auto; }
    .institution { text-align: center; font-size: 11pt; font-weight: bold; margin: 0 0 1.5mm; }
    h1 { text-align: center; font-size: 18pt; letter-spacing: 1.2pt; margin: 1.5mm 0 2.5mm; }
    .watermark { text-align: center; font-size: 9pt; letter-spacing: 1.5pt; font-weight: bold; color: #7a4a00; margin: 0 0 2mm; }
    .certify { text-align: justify; font-size: 10pt; margin: 0 0 1.5mm; }
    .summary { text-align: justify; font-size: 8.5pt; margin: 0 0 2.5mm; }
    .records { table-layout: fixed; width: 100%; border: 0.6pt solid #6d8874; font-size: 8pt; }
    .records thead { display: table-header-group; }
    .records th { background-color: #e6efe8; border: 0.5pt solid #6d8874; padding: 3pt 2.5pt; text-align: left; font-size: 7.8pt; }
    .records td { background-color: #ffffff; border: 0.5pt solid #9fb4a5; padding: 3pt 2.5pt; vertical-align: top; word-wrap: break-word; overflow-wrap: break-word; text-align: left; }
    .records tr.alt td { background-color: #f4f8f5; }
    .records tr { page-break-inside: avoid; }
    .records .num { text-align: center; }
    .records .col-num { width: 5%; }
    .records .col-type { width: 12%; }
    .records .col-title { width: 26%; }
    .records .col-features { width: 37%; }
    .records .col-part { width: 20%; }
    .record-title { font-weight: bold; font-size: 8.3pt; margin: 0 0 0.6mm; }
    .line { margin: 0 0 0.8mm; }
    .muted { font-size: 7.4pt; }
    .signature-area { page-break-inside: avoid; margin-top: 5mm; }
    .place-date { text-align:') ||
TO_CLOB(' right; margin: 0 0 1.5mm; }
    .signature-block { text-align: center; width: 80mm; margin: 0 auto; page-break-inside: avoid; }
    .signature-image { height: 15mm; width: auto; }
    .signature-placeholder { border: 0.7pt dashed #6d8874; width: 60mm; height: 14mm; margin: 0 auto 1mm; line-height: 14mm; font-size: 8pt; color: #4d6455; }
    .signer-name { font-weight: bold; margin: 1mm 0 0; }
    .signer-role { margin: 0; }
    .signed-date { margin: 0; font-size: 8pt; }
    .reference { text-align: center; font-size: 7.5pt; margin-top: 2mm; }
    .footer { position: running(certificate-footer); width: 100%; text-align: center;
      font: 7.5pt TechnicalSans, sans-serif; line-height: 1.4; color: #243a2c; }
    .footer p { margin: 0.5mm 0; }
    .notice { border-top: 0.6pt solid #6d8874; padding-top: 1.5mm; font-weight: bold; }
    .page-number:before { content: "Página " counter(page) " de " counter(pages); }
    .compact .records { font-size: 7pt; }
    .compact .records th { font-size: 7pt; padding: 2pt; }
    .compact .records td { padding: 2pt; }
    .compact .record-title { font-size: 7.3pt; }
    .compact .muted { font-size: 6.6pt; }
  </style>
</head>
<body class="{{density}}">
  <footer class="footer">
    <p class="notice">{{footerNotice}}</p>
    <p>{{identifier}} · <span class="page-number"></span></p>
  </footer>
  {{content}}
</body>
</html>
'), 'ACTIVA');
