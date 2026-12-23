import CheckCircleRounded from '@mui/icons-material/CheckCircleRounded';
import CancelRounded from '@mui/icons-material/CancelRounded';
import RadioButtonUncheckedRounded from '@mui/icons-material/RadioButtonUncheckedRounded';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import LinearProgress from '@mui/material/LinearProgress';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import { useState, type ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Link, useParams } from 'react-router';
import { useApprovalQuery, useDecideApprovalMutation } from '../../api/api';
import { errorMessage } from '../../api/errors';
import type { ApprovalDetail, ApprovalStep } from '../../api/types';
import { useAppSelector } from '../../app/store';
import { comma, formatDate, formatDateTime, formatMoney } from '../../i18n/format';
import { PageHeader } from '../../ui/PageHeader';
import { useToast } from '../../ui/Toast';

export function ApprovalPage() {
  const { id = '' } = useParams();
  const { t } = useTranslation();
  const { currentData: detail, error } = useApprovalQuery(id);

  if (!detail) {
    if (error) return <Alert severity="error">{errorMessage(error, t)}</Alert>;
    return <LinearProgress aria-label={t('common.loading')} />;
  }
  return <Request key={detail.approval.id} detail={detail} />;
}

function Request({ detail }: { detail: ApprovalDetail }) {
  const { t, i18n } = useTranslation();
  const role = useAppSelector((s) => s.auth.user?.role);
  const { approval, offer } = detail;
  const money = (value: number) => formatMoney(value, offer.salaryCurrency, i18n.language);
  const salary =
    offer.salaryMin !== null && offer.salaryMax !== null
      ? t('approvals.salaryRange', { min: money(offer.salaryMin), max: money(offer.salaryMax) })
      : offer.salaryMin !== null || offer.salaryMax !== null
        ? money((offer.salaryMin ?? offer.salaryMax)!)
        : null;
  const contract = [
    t(`offers.contract.${offer.contractType}`),
    offer.durationMonths ? t('approvals.months', { count: offer.durationMonths }) : null,
  ].filter(Boolean);

  return (
    <Box sx={{ maxWidth: 760 }}>
      <PageHeader
        title={offer.title}
        description={t('approvals.requestedBy', {
          name: approval.requestedByName,
          date: formatDate(approval.requestedAt, i18n.language),
        })}
        actions={
          role !== 'HIRING_MANAGER' && (
            <Button component={Link} to={`/offres/${offer.id}`}>
              {t('approvals.openOffer')}
            </Button>
          )
        }
      />
      {approval.note && (
        <Box
          component="blockquote"
          sx={{
            m: 0,
            mb: 3,
            paddingInlineStart: 2,
            borderInlineStart: '3px solid',
            borderColor: 'primary.main',
            whiteSpace: 'pre-line',
          }}
        >
          <bdi>{approval.note}</bdi>
        </Box>
      )}

      <Box
        component="dl"
        sx={{ m: 0, mb: 4, display: 'grid', gridTemplateColumns: { xs: '1fr', sm: '220px 1fr' }, columnGap: 2, rowGap: 0.75 }}
      >
        <Fact label={t('approvals.budgetFact')}>{approval.budget !== null ? money(approval.budget) : null}</Fact>
        <Fact label={t('approvals.salary')}>
          {salary && `${salary} (${t(`offers.period.${offer.salaryPeriod}`).toLocaleLowerCase(i18n.language)})`}
        </Fact>
        <Fact label={t('approvals.contract')}>{contract.join(comma(i18n.language))}</Fact>
        <Fact label={t('approvals.location')}>
          {[offer.city, t(`offers.workMode.${offer.workMode}`)].filter(Boolean).join(comma(i18n.language))}
        </Fact>
        <Fact label={t('approvals.manager')}>{offer.managerName}</Fact>
        <Fact label={t('approvals.recruiter')}>{offer.recruiterName}</Fact>
      </Box>

      <Typography variant="h2" sx={{ mb: 1 }}>
        {t('approvals.steps')}
      </Typography>
      <Box component="ol" sx={{ m: 0, mb: 3, p: 0, listStyle: 'none', borderTop: 1, borderColor: 'divider' }}>
        {approval.steps.map((step, index) => (
          <Step key={index} step={step} current={approval.currentStep === index} />
        ))}
      </Box>
      {approval.status === 'CANCELLED' && (
        <Alert severity="warning" sx={{ mb: 3 }}>
          {t(approval.offerChanged ? 'approvals.offerChanged' : 'approvals.cancelled')}
        </Alert>
      )}
      {approval.canDecide && <DecisionForm id={approval.id} />}

      <Box component="details" sx={{ borderTop: 1, borderColor: 'divider', pt: 2 }}>
        <Box component="summary" sx={{ cursor: 'pointer', fontWeight: 700 }}>
          {t('approvals.description')}
        </Box>
        <Typography dir="auto" sx={{ mt: 1.5, whiteSpace: 'pre-wrap' }}>
          {offer.description}
        </Typography>
      </Box>
    </Box>
  );
}

function Fact({ label, children }: { label: string; children: ReactNode }) {
  const { t } = useTranslation();
  return (
    <>
      <Typography component="dt" color="textSecondary">
        {label}
      </Typography>
      <Typography component="dd" sx={{ m: 0, mb: { xs: 1, sm: 0 } }}>
        {children || t('approvals.notSpecified')}
      </Typography>
    </>
  );
}

function Step({ step, current }: { step: ApprovalStep; current: boolean }) {
  const { t, i18n } = useTranslation();
  const timeZone = useAppSelector((s) => s.auth.company?.timezone);
  const icon =
    step.decision === 'APPROVED' ? (
      <CheckCircleRounded color="success" />
    ) : step.decision === 'REJECTED' ? (
      <CancelRounded color="error" />
    ) : (
      <RadioButtonUncheckedRounded sx={{ color: current ? 'primary.main' : 'text.secondary' }} />
    );
  return (
    <Box component="li" sx={{ display: 'flex', gap: 1.5, py: 1.5, borderBottom: 1, borderColor: 'divider' }}>
      {icon}
      <Box sx={{ minWidth: 0 }}>
        <Typography variant="subtitle2">
          <bdi>{step.name}</bdi>
        </Typography>
        <Typography variant="body2" color="textSecondary">
          {step.approverName}
        </Typography>
        <Typography variant="body2" sx={{ fontWeight: current ? 700 : 400 }}>
          {step.decidedAt
            ? t(`approvals.decision.${step.decision}`, { date: formatDateTime(step.decidedAt, i18n.language, timeZone) })
            : current
              ? t('approvals.decision.current')
              : t('approvals.decision.PENDING')}
        </Typography>
        {step.comment && (
          <Typography variant="body2" sx={{ mt: 0.5, whiteSpace: 'pre-line' }}>
            <bdi>{step.comment}</bdi>
          </Typography>
        )}
      </Box>
    </Box>
  );
}

function DecisionForm({ id }: { id: string }) {
  const { t } = useTranslation();
  const toast = useToast();
  const [decide, { isLoading, error }] = useDecideApprovalMutation();
  const [comment, setComment] = useState('');
  const [missing, setMissing] = useState(false);

  const send = async (approve: boolean) => {
    if (!approve && !comment.trim()) {
      setMissing(true);
      return;
    }
    const result = await decide({ id, approve, comment: comment.trim() || undefined });
    if (!result.error) toast(t(approve ? 'approvals.done.approve' : 'approvals.done.reject'));
  };

  return (
    <Box sx={{ display: 'grid', gap: 1.5, mb: 3 }}>
      {Boolean(error) && <Alert severity="error">{errorMessage(error, t)}</Alert>}
      <TextField
        label={t('approvals.comment')}
        value={comment}
        onChange={(e) => {
          setComment(e.target.value);
          setMissing(false);
        }}
        error={missing}
        helperText={missing ? t('errors.approval.comment_required') : t('approvals.commentHint')}
        multiline
        minRows={2}
        slotProps={{ htmlInput: { maxLength: 1000, dir: 'auto' } }}
      />
      <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 1 }}>
        <Button variant="contained" disabled={isLoading} onClick={() => void send(true)}>
          {t('approvals.approve')}
        </Button>
        <Button color="error" disabled={isLoading} onClick={() => void send(false)}>
          {t('approvals.reject')}
        </Button>
      </Box>
    </Box>
  );
}
