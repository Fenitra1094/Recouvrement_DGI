<template>
  <!--
    Lettre de mise en demeure au format A4, convertie en PDF par utils/pdf.js.
    Même fichier dans les deux frontends : Frontend/CONTRIBUABLE et Frontend/DGI (src/components/MiseEnDemeureOfficielle.vue).
    La feuille est rendue hors de l'écran : seul le PDF est visible pour l'utilisateur.
  -->
  <div class="med-hors-ecran" aria-hidden="true">
    <div ref="feuille" class="med-feuille">
      <header class="med-entete">
        <div class="med-entete-gauche">
          <div>MINISTÈRE DE L'ÉCONOMIE ET DES FINANCES</div>
          <div class="med-tirets">--------------------</div>
          <div>DIRECTION GÉNÉRALE DES IMPÔTS</div>
          <div class="med-tirets">--------------------</div>
          <div>{{ (med.centreFiscal || 'Centre fiscal').toUpperCase() }}</div>
          <div v-if="med.adresseCentre" class="med-petit">{{ med.adresseCentre }}</div>
        </div>
        <div class="med-entete-droite">
          <div class="med-republique">REPOBLIKAN'I MADAGASIKARA</div>
          <div class="med-devise">Fitiavana – Tanindrazana – Fandrosoana</div>
          <div class="med-ref">N° {{ med.reference }}</div>
        </div>
      </header>

      <div class="med-lieu">{{ med.centreFiscal || 'Centre fiscal' }}, le {{ date(med.dateMiseEnDemeure) }}</div>

      <div class="med-destinataire">
        <div class="med-destinataire-titre">À l'attention de :</div>
        <div class="med-gras">{{ med.raisonSociale }}</div>
        <div>NIF : <strong>{{ med.nif }}</strong></div>
        <div v-if="med.adresse">{{ med.adresse }}</div>
        <div v-if="med.telephone">Tél. : {{ med.telephone }}</div>
      </div>

      <h1 class="med-titre">MISE EN DEMEURE</h1>
      <div class="med-objet"><strong>Objet :</strong> mise en demeure de régulariser votre situation fiscale</div>

      <p>Madame, Monsieur,</p>
      <p>
        Malgré les relances qui vous ont été adressées, les obligations fiscales ci-dessous restent non régularisées
        à la date de la présente :
      </p>

      <table class="med-tableau">
        <thead>
          <tr>
            <th>Impôt</th>
            <th>Période</th>
            <th>Date limite</th>
            <th class="med-num">Retard</th>
            <th class="med-num">Montant dû</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="(l, i) in med.lignes" :key="i">
            <td><strong>{{ l.impot }}</strong><div class="med-petit">{{ l.impotLibelle }}</div></td>
            <td>{{ periode(l) }}</td>
            <td>{{ date(l.dateLimite) }}</td>
            <td class="med-num">{{ l.joursRetard }} j</td>
            <td class="med-num">
              <template v-if="l.nature === 'DECLARATION'"><em>Déclaration non déposée</em></template>
              <template v-else>{{ montant(l.montant) }} Ar</template>
            </td>
          </tr>
        </tbody>
        <tfoot>
          <tr v-if="nbImpayees">
            <td colspan="4">Total dû à la date de la présente (principal et pénalités)</td>
            <td class="med-num">{{ montant(total) }} Ar</td>
          </tr>
          <tr v-if="nbNonDeclarees">
            <td colspan="4">Déclarations à déposer (montant calculé au dépôt, pénalités comprises)</td>
            <td class="med-num">{{ nbNonDeclarees }}</td>
          </tr>
        </tfoot>
      </table>

      <p>
        En conséquence, vous êtes <strong>mis en demeure de régulariser votre situation dans un délai de
        {{ med.delaiJours }} jours</strong> à compter de la date de la présente, soit
        <strong>au plus tard le {{ date(med.dateLimiteRegularisation) }}</strong>
        <template v-if="nbNonDeclarees && nbImpayees">, en déposant les déclarations manquantes et en payant les sommes dues</template>
        <template v-else-if="nbNonDeclarees">, en déposant les déclarations manquantes et en payant l'impôt correspondant</template>
        <template v-else>, en payant les sommes dues</template>.
        Les pénalités de retard continuent de courir jusqu'au paiement complet.
      </p>
      <p>
        À défaut de régularisation dans ce délai, l'administration fiscale pourra engager à votre encontre les mesures
        de recouvrement forcé prévues par la réglementation, notamment un avis à tiers détenteur (ATD) auprès de vos
        banques et de vos débiteurs.
      </p>
      <p>
        Si vous avez régularisé votre situation entre-temps, veuillez ne pas tenir compte de la présente et vous
        présenter au centre fiscal muni de vos justificatifs.
      </p>
      <p>Veuillez agréer, Madame, Monsieur, l'expression de nos salutations distinguées.</p>

      <div class="med-signature">
        <div>Le Chef du Centre fiscal</div>
        <div class="med-cadre-signature">Signature et cachet</div>
      </div>

      <footer class="med-pied">
        Mise en demeure n° {{ med.reference }} — document établi par HETRA-RINDRA, système de recouvrement de la DGI.
        Montants calculés à la date de la mise en demeure.
      </footer>
    </div>
  </div>
</template>

<script setup>
import { computed, ref } from 'vue'
import { telechargerPdf } from '@/utils/pdf'

const props = defineProps({
  // { reference, dateMiseEnDemeure, dateLimiteRegularisation, delaiJours, nif, raisonSociale, adresse, telephone,
  //   centreFiscal, adresseCentre, lignes: [{ nature, impot, impotLibelle, periode, annee, dateLimite, joursRetard, montant }] }
  med: { type: Object, required: true },
})

const feuille = ref(null)

const nbNonDeclarees = computed(() => props.med.lignes.filter((l) => l.nature === 'DECLARATION').length)
const nbImpayees = computed(() => props.med.lignes.length - nbNonDeclarees.value)
const total = computed(() => props.med.lignes.reduce((t, l) => t + Number(l.montant || 0), 0))

const MOIS = ['janvier', 'février', 'mars', 'avril', 'mai', 'juin', 'juillet', 'août', 'septembre', 'octobre', 'novembre', 'décembre']

function date(iso) {
  if (!iso) return '—'
  return new Date(iso).toLocaleDateString('fr-FR', { day: '2-digit', month: 'long', year: 'numeric' })
}
function montant(v) {
  return Number(v || 0).toLocaleString('fr-FR', { maximumFractionDigits: 0 })
}
function periode(l) {
  const p = l.periode || ''
  let m
  if ((m = p.match(/^M(\d{1,2})$/))) return `${MOIS[Number(m[1]) - 1]} ${l.annee ?? ''}`
  if ((m = p.match(/^T([1-4])$/))) return `${m[1]}${m[1] === '1' ? 'er' : 'e'} trimestre ${l.annee ?? ''}`
  if ((m = p.match(/^A(\d{4})$/))) return `Exercice ${m[1]}`
  return `${p} ${l.annee ?? ''}`
}

async function telecharger() {
  await telechargerPdf(feuille.value, `Mise_en_demeure_${props.med.reference}`)
}

defineExpose({ telecharger })
</script>

<style scoped>
.med-hors-ecran { position: fixed; left: -10000px; top: 0; pointer-events: none; }
.med-feuille {
  width: 210mm; min-height: 297mm; box-sizing: border-box; padding: 16mm 18mm 14mm;
  background: #fff; color: #111; font-family: Arial, Helvetica, sans-serif; font-size: 10.5pt; line-height: 1.45;
  display: flex; flex-direction: column;
}
.med-entete { display: flex; justify-content: space-between; gap: 10mm; font-size: 8.5pt; font-weight: bold; }
.med-entete-gauche { text-align: center; }
.med-entete-droite { text-align: center; }
.med-tirets { font-weight: normal; letter-spacing: 1px; }
.med-petit { font-size: 8pt; font-weight: normal; color: #444; }
.med-republique { font-size: 9.5pt; }
.med-devise { font-style: italic; font-weight: normal; }
.med-ref { margin-top: 4mm; padding: 1.5mm 3mm; border: 1.5px solid #111; font-size: 10pt; display: inline-block; }
.med-lieu { margin-top: 8mm; text-align: right; }
.med-destinataire { margin: 6mm 0 0 auto; width: 80mm; padding: 3mm 4mm; border: 1px solid #999; }
.med-destinataire-titre { font-size: 8.5pt; color: #444; }
.med-gras { font-weight: bold; }
.med-titre { margin: 8mm 0 2mm; text-align: center; font-size: 17pt; letter-spacing: 3px; text-decoration: underline; }
.med-objet { margin-bottom: 5mm; text-align: center; }
.med-feuille p { margin: 0 0 3mm; text-align: justify; }
.med-tableau { width: 100%; border-collapse: collapse; margin: 2mm 0 5mm; font-size: 9.5pt; }
.med-tableau th, .med-tableau td { border: 1px solid #555; padding: 1.8mm 2.2mm; text-align: left; vertical-align: top; }
.med-tableau th { background: #e9edf3; font-size: 8.5pt; text-transform: uppercase; }
.med-tableau tfoot td { font-weight: bold; background: #f6f7f9; }
.med-num { text-align: right !important; white-space: nowrap; }
.med-signature { margin: 8mm 0 0 auto; width: 70mm; text-align: center; font-weight: bold; }
.med-cadre-signature { margin-top: 3mm; height: 26mm; border: 1px dashed #888; display: flex; align-items: flex-end;
  justify-content: center; padding-bottom: 2mm; font-size: 8pt; font-weight: normal; color: #777; }
.med-pied { margin-top: auto; padding-top: 4mm; border-top: 1px solid #bbb; font-size: 7.5pt; color: #555; text-align: center; }
</style>
