/** Un CV d'une page, en texte : assez pour que l'analyse y lise des compétences et des coordonnées. */
export function cvPdf(lines: string[]): Buffer {
  const escape = (text: string) => text.replace(/[\\()]/g, (c) => `\\${c}`);
  const content = `BT /F1 11 Tf 16 TL 60 780 Td ${lines.map((line) => `(${escape(line)}) Tj T*`).join(' ')} ET`;
  const objects = [
    '<< /Type /Catalog /Pages 2 0 R >>',
    '<< /Type /Pages /Kids [3 0 R] /Count 1 >>',
    '<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>',
    '<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>',
    `<< /Length ${Buffer.byteLength(content, 'latin1')} >>\nstream\n${content}\nendstream`,
  ];
  let body = '%PDF-1.4\n';
  const offsets = objects.map((object, index) => {
    const offset = Buffer.byteLength(body, 'latin1');
    body += `${index + 1} 0 obj\n${object}\nendobj\n`;
    return offset;
  });
  const start = Buffer.byteLength(body, 'latin1');
  body += `xref\n0 ${objects.length + 1}\n0000000000 65535 f \n`;
  body += offsets.map((offset) => `${String(offset).padStart(10, '0')} 00000 n \n`).join('');
  body += `trailer\n<< /Size ${objects.length + 1} /Root 1 0 R >>\nstartxref\n${start}\n%%EOF\n`;
  return Buffer.from(body, 'latin1');
}

export const sampleCv = (firstName: string, lastName: string, email: string) =>
  cvPdf([
    `${firstName} ${lastName}`,
    'Développeur Java à Casablanca',
    `${email}  +212 6 12 34 56 78`,
    'Expérience',
    '2020 - 2025 : Développeur back-end chez Atlas Logiciels, Casablanca',
    'API REST en Java et Spring Boot, base PostgreSQL, Docker',
    'Formation',
    "2020 : Diplôme d'ingénieur en informatique",
    'Compétences : Java, Spring Boot, PostgreSQL, Docker, Git',
    'Langues : français (C1), anglais (B2), arabe (langue maternelle)',
  ]);
