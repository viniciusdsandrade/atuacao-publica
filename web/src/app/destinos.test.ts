import test from 'node:test';
import assert from 'node:assert/strict';

import { destinosDaLista, rotuloDoDestino, textoDaAssinatura, textoDoDestino } from './destinos.ts';
import type { Registro } from './modelo.ts';

const registro = (campos: Record<string, unknown>) => ({ fonte_id: 'camara-arquivos', url_origem: '', capturado_em: '', ...campos }) as Registro;

test('o destino sai por extenso, com a norma só quando a fonte diz qual (ADR-0183)', () => {
  assert.equal(textoDoDestino(registro({ destino: 'norma', norma: 'Lei nº 1 de 02/01/2026' })), 'Até onde foi: Virou lei ou outra norma (Lei nº 1 de 02/01/2026)');
  assert.equal(textoDoDestino(registro({ destino: 'norma' })), 'Até onde foi: Virou lei ou outra norma');
  assert.equal(textoDoDestino(registro({ situacao: 'Arquivada' })), null);
  assert.equal(rotuloDoDestino('toString'), null);
  assert.equal(rotuloDoDestino('fracassou'), null);
});

test('a assinatura diz quantos são os autores e separa quem só apoiou (ADR-0183)', () => {
  assert.equal(textoDaAssinatura(registro({ destino: 'norma', proponente: true, autores_total: 27 })), 'Um dos 27 autores');
  assert.equal(textoDaAssinatura(registro({ destino: 'norma', proponente: false, autores_total: 27 })), 'Assinou em apoio, sem ser autor');
  assert.equal(textoDaAssinatura(registro({ destino: 'norma', proponente: true })), null);
  assert.equal(textoDaAssinatura(registro({ destino: 'norma', proponente: null })), null);
  assert.equal(textoDaAssinatura(registro({ proponente: false })), null, 'requerimento não tem destino');
});

test('o seletor só oferece o que a lista tem, sem contagem, e mantém o escolhido (ADR-0183)', () => {
  assert.deepEqual(destinosDaLista(['encerrado', undefined, 'norma', 'norma'], ''), [
    { destino: 'norma', rotulo: 'Virou lei ou outra norma' },
    { destino: 'encerrado', rotulo: 'Arquivado, rejeitado ou retirado' },
  ]);
  assert.deepEqual(destinosDaLista([undefined], 'vetado'), [{ destino: 'vetado', rotulo: 'Vetado' }]);
  assert.deepEqual(destinosDaLista([undefined, null], ''), []);
});
