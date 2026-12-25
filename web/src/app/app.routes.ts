import { Routes } from '@angular/router';

import { Lista } from './lista/lista';
import { TITULOS, tituloDaCasa, tituloDosEleitos } from './metadados';
import { Perfil } from './perfil/perfil';

// A lista e o perfil entram no arquivo inicial: são as duas portas de entrada do site.
// As outras páginas vêm em arquivos separados, baixados em segundo plano alguns segundos depois da primeira tela (app.config.ts).
// Os títulos das páginas de endereço fixo vêm de metadados.ts: são os mesmos do HTML servido (ADR-0165).
// "indexar: false" tira da busca a página que depende da escolha de cada visitante.
export const routes: Routes = [
  { path: '', component: Lista, title: TITULOS[''] },
  { path: 'politico/:id', component: Perfil, title: 'Perfil · Atuação Pública' },
  {
    path: 'politico/:id/emendas-apoiadas',
    loadComponent: () => import('./apoios/apoios').then((m) => m.Apoios),
    title: 'Emendas de comissão e de relator · Atuação Pública',
  },
  {
    path: 'politico/:id/custo',
    loadComponent: () => import('./custo/custo').then((m) => m.CustoDoMandatoPagina),
    title: 'Custo do mandato · Atuação Pública',
  },
  {
    path: 'politico/:id/emendas-por-lugar',
    loadComponent: () => import('./destino/destino').then((m) => m.Destino),
    title: 'Emendas por lugar · Atuação Pública',
  },
  {
    path: 'politico/:id/mandato/:inicio',
    loadComponent: () => import('./mandato/mandato').then((m) => m.PaginaDoMandato),
    title: 'Balanço do mandato · Atuação Pública',
  },
  {
    path: 'politico/:id/:bloco/:ano',
    loadComponent: () => import('./detalhe/detalhe').then((m) => m.Detalhe),
    title: 'Registros do ano · Atuação Pública',
  },
  {
    path: 'votacoes',
    loadComponent: () => import('./votacoes/votacoes').then((m) => m.Votacoes),
    title: TITULOS.votacoes,
  },
  {
    path: 'votacao/:casa/:id',
    loadComponent: () => import('./votacao/votacao').then((m) => m.Votacao),
    title: 'Votação · Atuação Pública',
  },
  {
    path: 'representantes',
    loadComponent: () => import('./representantes/representantes').then((m) => m.Representantes),
    title: TITULOS.representantes,
  },
  {
    path: 'representantes/:lugar',
    loadComponent: () => import('./representantes/lugar-representado').then((m) => m.LugarRepresentado),
    title: 'Quem me representa · Atuação Pública',
  },
  {
    path: 'emendas',
    loadComponent: () => import('./emendas/emendas').then((m) => m.Emendas),
    title: TITULOS.emendas,
  },
  {
    path: 'emendas/coletivas',
    loadComponent: () => import('./coletivas/coletivas').then((m) => m.Coletivas),
    title: 'Emendas de bancada, de comissão e de relator · Atuação Pública',
  },
  {
    path: 'emendas/:lugar/bancada',
    loadComponent: () => import('./lugar/lugar').then((m) => m.Lugar),
    title: 'Emendas de bancada · Atuação Pública',
    data: { bancada: true },
  },
  {
    path: 'emendas/:lugar/comissao-e-relator',
    loadComponent: () => import('./apoios/apoios').then((m) => m.Apoios),
    title: 'Emendas de comissão e de relator · Atuação Pública',
  },
  {
    path: 'emendas/:lugar',
    loadComponent: () => import('./lugar/lugar').then((m) => m.Lugar),
    title: 'Emendas por município · Atuação Pública',
  },
  {
    path: 'emenda/:codigo',
    loadComponent: () => import('./emenda/emenda').then((m) => m.Emenda),
    title: 'Emenda · Atuação Pública',
  },
  {
    path: 'fornecedores',
    loadComponent: () => import('./fornecedores/fornecedores').then((m) => m.Fornecedores),
    title: TITULOS.fornecedores,
  },
  {
    path: 'fornecedor/:raiz',
    loadComponent: () => import('./fornecedor/fornecedor').then((m) => m.Fornecedor),
    title: 'Fornecedor · Atuação Pública',
  },
  {
    path: 'eleitos/:eleicao',
    loadComponent: () => import('./eleitos/eleitos').then((m) => m.Eleitos),
    title: (rota) => tituloDosEleitos(rota.paramMap.get('eleicao') ?? ''),
  },
  { path: 'eleitos', redirectTo: 'eleitos/2026' },
  {
    path: 'casas/:casa',
    loadComponent: () => import('./casas/casas').then((m) => m.Casas),
    title: tituloDaCasa(null),
  },
  { path: 'casas', redirectTo: 'casas/camara-dos-deputados' },
  {
    path: 'partidos',
    loadComponent: () => import('./partidos/partidos').then((m) => m.Partidos),
    title: TITULOS.partidos,
  },
  {
    path: 'partidos/:partido',
    loadComponent: () => import('./partido/partido').then((m) => m.Partido),
    title: 'Partido · Atuação Pública',
  },
  {
    path: 'acompanhados',
    loadComponent: () => import('./acompanhados/acompanhados').then((m) => m.Acompanhados),
    title: TITULOS.acompanhados,
    data: { indexar: false },
  },
  {
    path: 'comparar',
    loadComponent: () => import('./comparar/comparar').then((m) => m.Comparar),
    title: TITULOS.comparar,
    data: { indexar: false },
  },
  {
    path: 'dados-abertos',
    loadComponent: () => import('./dados-abertos/dados-abertos').then((m) => m.DadosAbertos),
    title: TITULOS['dados-abertos'],
  },
  {
    path: 'estado',
    loadComponent: () => import('./estado/estado').then((m) => m.Estado),
    title: TITULOS.estado,
  },
  {
    path: 'como-funciona',
    loadComponent: () => import('./doc/doc').then((m) => m.Doc),
    data: { arquivo: 'COMO_FUNCIONA.md' },
    title: TITULOS['como-funciona'],
  },
  {
    path: 'metodologia',
    loadComponent: () => import('./doc/doc').then((m) => m.Doc),
    data: { arquivo: 'METODOLOGIA.md' },
    title: TITULOS.metodologia,
  },
  {
    path: 'fontes',
    loadComponent: () => import('./doc/doc').then((m) => m.Doc),
    data: { arquivo: 'FONTES.md' },
    title: TITULOS.fontes,
  },
  {
    path: 'politica-editorial',
    loadComponent: () => import('./doc/doc').then((m) => m.Doc),
    data: { arquivo: 'POLITICA_EDITORIAL.md' },
    title: TITULOS['politica-editorial'],
  },
  {
    path: 'contribuir',
    loadComponent: () => import('./doc/doc').then((m) => m.Doc),
    data: { arquivo: 'CONTRIBUTING.md' },
    title: TITULOS.contribuir,
  },
  { path: '**', redirectTo: '' },
];
