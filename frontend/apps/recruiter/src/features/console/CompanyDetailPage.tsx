import SupportAgentOutlined from '@mui/icons-material/SupportAgentOutlined';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import Paper from '@mui/material/Paper';
import Typography from '@mui/material/Typography';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { useParams } from 'react-router';
import { usePlatformCompanyQuery } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { CompanyDetail, Invoice } from '../../api/types';
import { formatNumber } from '../../i18n/format';
import { BackLink } from '../../ui/BackLink';
import { PageHeader } from '../../ui/PageHeader';
import { Section } from '../../ui/Section';
import { formatPrice } from '../billing/format';
import { InvoiceTable } from '../billing/InvoiceTable';
import { StatusDot, SubscriptionNote } from '../billing/SubscriptionStatusLine';
import { UsageBars } from '../billing/UsageBars';
import { AdjustDialog, CancelDialog, PaymentDialog, SupportDialog } from './dialogs';

export function CompanyDetailPage() {
  const { t } = useTranslation();
  const { id = '' } = useParams();
  const { data, isLoading, error } = usePlatformCompanyQuery(id);

  return (
    <Box sx={{ maxWidth: 1040 }}>
      <Box sx={{ mb: 1 }}>
        <BackLink to="/plateforme/entreprises" label={t('console.back')} />
      </Box>
      {isLoading && <LinearProgress aria-label={t('common.loading')} />}
      {error && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      {data && <Detail detail={data} />}
    </Box>
  );
}

function Detail({ detail }: { detail: CompanyDetail }) {
  const { t, i18n } = useTranslation();
  const [adjusting, setAdjusting] = useState(false);
  const [supporting, setSupporting] = useState(false);
  const [paying, setPaying] = useState<Invoice | null>(null);
  const [cancelling, setCancelling] = useState<Invoice | null>(null);
  const { company, subscription: overview, compliance, invoices } = detail;

  return (
    <>
      <PageHeader
        title={company.name}
        description={t(`console.type.${company.type}`)}
        actions={
          <Button variant="contained" startIcon={<SupportAgentOutlined />} onClick={() => setSupporting(true)}>
            {t('console.support')}
          </Button>
        }
      />
      <Box sx={{ display: 'grid', gap: 2, gridTemplateColumns: { md: '3fr 2fr' }, alignItems: 'start', mb: 3 }}>
        <Paper component="section" variant="outlined" sx={{ p: 3, display: 'grid', gap: 2 }}>
          <Box sx={{ display: 'flex', flexWrap: 'wrap', justifyContent: 'space-between', gap: 1 }}>
            <Typography variant="h2">{t('console.subscription')}</Typography>
            <StatusDot status={overview.subscription.status} />
          </Box>
          <Box>
            <Typography sx={{ fontWeight: 700 }}>{overview.plan.name}</Typography>
            <Typography color="textSecondary">
              {t('billing.perMonth', { price: formatPrice(overview.plan.monthlyPrice, i18n.language) })}
            </Typography>
          </Box>
          <Box>
            <SubscriptionNote subscription={overview.subscription} />
          </Box>
          <UsageBars usage={overview.usage} plan={overview.plan} />
          <Box>
            <Button variant="outlined" onClick={() => setAdjusting(true)}>
              {t('console.adjust')}
            </Button>
          </Box>
        </Paper>

        <Paper component="section" variant="outlined" sx={{ p: 3 }}>
          <Typography variant="h2" sx={{ mb: 2 }}>
            {t('console.compliance')}
          </Typography>
          <Box component="dl" sx={{ m: 0, display: 'grid', gap: 1.5 }}>
            <Fact label={t('console.retention')} value={t('console.months', { count: compliance.retentionMonths })} />
            <Fact label={t('console.expiring')} value={formatNumber(compliance.expiringSoon, i18n.language)} />
            <Fact label={t('console.erased')} value={formatNumber(compliance.erased, i18n.language)} />
          </Box>
        </Paper>
      </Box>

      <Section title={t('console.invoices')}>
        <InvoiceTable
          invoices={invoices}
          actions={(invoice) =>
            invoice.status === 'ISSUED' && (
              <>
                <Button size="small" onClick={() => setPaying(invoice)}>
                  {t('console.markPaid')}
                </Button>
                <Button size="small" color="error" onClick={() => setCancelling(invoice)}>
                  {t('console.cancelInvoice')}
                </Button>
              </>
            )
          }
        />
      </Section>

      {adjusting && <AdjustDialog company={company} overview={overview} onClose={() => setAdjusting(false)} />}
      {supporting && <SupportDialog company={company} onClose={() => setSupporting(false)} />}
      {paying && <PaymentDialog companyId={company.id} invoice={paying} onClose={() => setPaying(null)} />}
      {cancelling && <CancelDialog companyId={company.id} invoice={cancelling} onClose={() => setCancelling(null)} />}
    </>
  );
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <Box>
      <Typography component="dt" variant="body2" color="textSecondary">
        {label}
      </Typography>
      <Typography component="dd" sx={{ m: 0, fontWeight: 700 }}>
        {value}
      </Typography>
    </Box>
  );
}
