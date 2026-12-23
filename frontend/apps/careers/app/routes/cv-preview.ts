import { callApi } from '../lib/api.server';
import { MAX_CV_BYTES } from '../lib/application';
import { resolveSite } from '../lib/site.server';
import type { CvPreview } from '../lib/types';
import type { Route } from './+types/cv-preview';

/**
 * Lecture du CV choisi, pour pré-remplir le formulaire ; rien n'est enregistré. C'est une aide : un
 * échec laisse simplement les champs vides.
 */
export async function action({ request, params, context }: Route.ActionArgs): Promise<CvPreview> {
  try {
    const site = await resolveSite(request, params.company, context);
    const cv = (await request.formData()).get('cv');
    if (!(cv instanceof File) || cv.size === 0 || cv.size > MAX_CV_BYTES) {
      return {};
    }
    const body = new FormData();
    body.set('cv', cv, cv.name);
    const response = await callApi(`/api/v1/public/companies/${site.company.slug}/cv-preview`, context, {
      method: 'POST',
      body,
    });
    return response.ok ? ((await response.json()) as CvPreview) : {};
  } catch {
    return {};
  }
}
