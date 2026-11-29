import { useEffect, useState } from 'react';
import QRCode from 'qrcode';

export default function TicketQr({ value, size = 176 }: { value: string; size?: number }) {
  const [source, setSource] = useState<string | null>(null);
  const [error, setError] = useState(false);

  useEffect(() => {
    let active = true;
    setSource(null);
    setError(false);
    QRCode.toDataURL(value, { width: size, margin: 1, errorCorrectionLevel: 'M' })
      .then((url) => {
        if (active) {
          setSource(url);
        }
      })
      .catch(() => {
        if (active) {
          setError(true);
        }
      });
    return () => {
      active = false;
    };
  }, [value, size]);

  if (error) {
    return <span className="qr-fallback">QR unavailable</span>;
  }
  if (!source) {
    return <span className="qr-fallback">Generating QR…</span>;
  }
  return <img className="ticket-qr" src={source} alt="Ticket QR code" width={size} height={size} />;
}
