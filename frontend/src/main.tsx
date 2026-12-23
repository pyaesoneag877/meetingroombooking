import { QueryClientProvider } from '@tanstack/react-query';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { RouterProvider } from 'react-router-dom';
import { queryClient } from '@/api/query-client';
import { router } from '@/app/router';
import { tokenStore } from '@/auth/token-store';
import { ThemeProvider } from '@/theme/ThemeProvider';
import './index.css';
import { AuthProvider } from '@/auth/AuthProvider';

// whatever was loaded belongs to the person whose session just ended
tokenStore.onSessionEnded(() => queryClient.clear());

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <QueryClientProvider client={queryClient}>
        <ThemeProvider>
          <AuthProvider>
            <RouterProvider router={router} />
          </AuthProvider>
        </ThemeProvider>
    </QueryClientProvider>
  </StrictMode>,
);