import { cleanup } from '@testing-library/react';
import { afterEach } from 'vitest';
import i18n, { ready } from '../i18n';

afterEach(cleanup);
await ready;
await i18n.changeLanguage('fr');
