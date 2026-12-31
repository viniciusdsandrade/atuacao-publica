// Roda antes da primeira pintura. É arquivo próprio porque a CSP do site não aceita script embutido.
// 1. Aplica o tema salvo, para a página não piscar no tema do aparelho antes de o site iniciar.
//    A chave é a mesma de src/app/tema.ts (um teste confere).
// 2. Troca o endereço antigo, com a rota depois do "#/", pelo novo, com a rota no caminho (ADR-0165).
//    O servidor não recebe o que vem depois do "#": quem chega por link antigo recebe a página inicial.
// 3. Pede o arquivo da página em paralelo com o código do site: o índice na página inicial e o perfil na página de um
//    político. O site usa esta resposta em vez de pedir de novo (src/app/dados.ts). Não é <link rel="preload">: o Safari
//    não reaproveita a pré-carga e baixaria duas vezes. O perfil vem compactado (ADR-0193): o pedido entrega os bytes,
//    e quem descompacta é o site.
(function () {
  try {
    var tema = localStorage.getItem('atuacao-publica:tema');
    if (tema === 'claro' || tema === 'escuro') {
      document.documentElement.setAttribute('data-tema', tema);
    }
  } catch (erro) {
    // Sem armazenamento local, vale o tema do aparelho.
  }

  // Raiz do site, com a barra no fim: vem do <base> da página. A rota é o que sobra do caminho depois dela.
  var raiz = new URL(document.baseURI);
  var rota = location.pathname.indexOf(raiz.pathname) === 0 ? location.pathname.slice(raiz.pathname.length) : null;
  var naInicial = rota === '' || rota === 'index.html';

  if (naInicial && location.hash.indexOf('#/') === 0) {
    // O que vem depois do "#" é de quem escreveu o link. O destino é montado sobre a raiz do site e conferido:
    // só vale no mesmo servidor e dentro do site.
    var destino = null;
    try {
      destino = new URL(raiz.href + location.hash.slice(2).replace(/^\/+/, ''));
    } catch (erro) {
      // Endereço que não se monta fica como está: a página inicial abre.
    }
    if (destino && destino.origin === location.origin && destino.pathname.indexOf(raiz.pathname) === 0) {
      if (destino.pathname === raiz.pathname) {
        // A página inicial já é esta. Só o endereço muda.
        try {
          history.replaceState(null, '', destino.href);
        } catch (erro) {
          // Sem a troca, a página inicial abre sem a busca do link.
        }
      } else {
        // Outra página: o servidor tem o HTML dela. Até ele chegar, a página inicial não aparece.
        document.documentElement.style.visibility = 'hidden';
        location.replace(destino.href);
        return;
      }
    }
  }

  if (rota === null || typeof fetch !== 'function') {
    return;
  }

  function pedir(caminho, emBytes) {
    var pedido = fetch(caminho).then(function (resposta) {
      if (!resposta.ok) {
        throw new Error(caminho + ': ' + resposta.status);
      }
      return emBytes ? resposta.arrayBuffer() : resposta.json();
    });
    // Se o pedido falhar, o site pede de novo pelo caminho normal. Aqui a falha só não vira erro solto no console.
    pedido.catch(function () {});
    return pedido;
  }

  // Lista de políticos: endereço sem rota, com ou sem a busca ("?q=...").
  if (naInicial) {
    window.indiceAdiantado = pedir('dados/index.json');
  }

  var perfil = /^politico\/([a-z0-9-]+)$/.exec(rota);
  if (perfil) {
    window.perfilAdiantado = { id: perfil[1], pedido: pedir('dados/politicos/' + perfil[1] + '.json.gz', true) };
  }
})();
