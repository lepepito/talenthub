import Snackbar from '@mui/material/Snackbar';
import { createContext, useCallback, useContext, useState, type ReactNode } from 'react';

const ToastContext = createContext<(message: string) => void>(() => undefined);

/** Courte confirmation après une action (« Membre ajouté »). */
export function ToastProvider({ children }: { children: ReactNode }) {
  const [message, setMessage] = useState<string | null>(null);
  const [open, setOpen] = useState(false);
  const show = useCallback((text: string) => {
    setMessage(text);
    setOpen(true);
  }, []);

  return (
    <ToastContext.Provider value={show}>
      {children}
      <Snackbar
        open={open}
        autoHideDuration={4000}
        onClose={(_, reason) => reason !== 'clickaway' && setOpen(false)}
        message={message}
        anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}
      />
    </ToastContext.Provider>
  );
}

export const useToast = () => useContext(ToastContext);
