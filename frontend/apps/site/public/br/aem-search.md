# Componente de busca para AEM e mecanismo de busca com IA para o AEM (Adobe Experience Manager)

> O Viglet Turing acrescenta respostas de IA com fontes, em streaming, e busca facetada
> por palavra-chave e semântica ao Adobe Experience Manager (AEM 6.5 e AEM as a Cloud
> Service), indexado pelo conector AEM do Viglet Dumont. Instalado nos seus servidores,
> open source (Apache 2.0).

Página: https://turing.viglet.org/br/aem-search/

## O que é a busca do AEM?

A busca do AEM é como as pessoas encontram o conteúdo gerenciado no Adobe Experience
Manager: páginas, componentes e assets do DAM. O Query Builder / Omnisearch de fábrica da
Adobe cobre buscas básicas por palavra-chave; para busca tolerante a erros, facetada e com
IA (resultados semânticos e respostas com fontes), você acrescenta uma camada de busca
dedicada. O Viglet Turing entrega essa camada, e o AEM continua sendo a fonte de verdade do
seu conteúdo.

## Como acrescentar busca com IA ao AEM (4 passos)

1. **Conecte o seu AEM.** Aponte o conector AEM do Viglet Turing para a sua instância de
   autoria ou de publicação. Ele percorre páginas, componentes e assets do DAM (extraindo
   o texto de PDFs e arquivos do Office) para um site de Navegação Semântica. Funciona com
   AEM 6.5+ e AEM as a Cloud Service, sem mudar os templates.
2. **Indexe no mecanismo que você escolher.** O conteúdo vai para o Apache Solr, o
   Elasticsearch ou um índice Lucene embutido com embeddings vetoriais, fora do repositório
   Oak do AEM. Os campos são descritos como código num manifesto versionado; o RRF híbrido
   funde a relevância por palavra-chave e a semântica.
3. **Coloque a interface onde quiser.** Monte a busca com IA e o chat com fontes num
   componente de página do AEM, num bloco do Adobe Edge Delivery Services (EDS) ou na sua
   própria SPA, com o SDK em JavaScript puro, sem dependências, ou com o React SDK. As
   respostas chegam por SSE, com citações que levam à página de origem.
4. **Transforme a busca num agente.** Configure um agente que chama as suas ferramentas,
   preenche slots de formulário, executa skills no padrão da Anthropic num sandbox Docker,
   se federa por MCP e usa as ferramentas nativas de cada LLM.

## Código pronto (JavaScript puro)

```html
<div id="turing-search"></div>
<script type="module">
  import {
    createTuringClient,
    createSearchController,
    createChatController,
  } from "https://esm.sh/@viglet/turing-sdk";

  // Live public demo: Adobe's WKND site, indexed from AEM.
  const client = createTuringClient({
    baseURL: "https://turing-demo.viglet.org/api",
  });
  const search = createSearchController(client, {
    site: "wknd-publish",
    locale: "en_US",
  });
  const chat = createChatController(client, { site: "wknd-publish" });

  search.subscribe((s) => render("#turing-search", s));
  search.query("surf camps in Bali");
</script>
```

## Como o Viglet Turing se compara (opções de busca para AEM)

| Recurso | Viglet Turing | Complemento de IA nativo do AEM | Busca nativa da Adobe |
| --- | --- | --- | --- |
| Respostas geradas por IA com citações | Sim | Sim | Não |
| Busca vetorial / semântica | Sim | Sim | Não |
| Streaming em tempo real por SSE | Sim | Sim | Não |
| Busca facetada e tolerante a erros | Sim | Parcial | Parcial |
| Indexa AEM 6.5 + AEM as a Cloud Service | Conector | Nativo | Sim |
| Extração de texto de PDFs e assets do DAM | Sim | Sim | Parcial |
| Busca além do AEM (CMS, bancos de dados, arquivos) | Sim | Não | Não |
| Agentes de IA, ferramentas e skills | Sim | Não | Não |
| Servidor e cliente MCP | Sim | Não | Não |
| Ferramentas nativas dos provedores (busca na web, código, uso do computador) | Sim | Não | Não |
| Provedores de LLM | OpenAI · Anthropic · Gemini · Bedrock · Ollama | OpenAI · Anthropic | Nenhum |
| Traga o seu próprio mecanismo de busca | Solr · Elasticsearch · Lucene | Não (Oak) | Não (Oak) |
| Open source (Apache 2.0) | Sim | Não | Não |
| Onde ficam o conteúdo e as consultas | Sua infraestrutura | Nuvem da Adobe | Nuvem da Adobe |

## O que ele acrescenta além de um complemento só para AEM

- **Um índice para todos os repositórios.** Reúna páginas e assets do AEM com WordPress,
  bancos de dados, compartilhamentos de arquivos e fontes REST num único índice.
- **Agentes, não só respostas.** Ferramentas, captura de slots de formulário, skills em
  sandbox e transferência para um humano deixam a caixa de busca agir sobre um pedido, não
  só respondê-lo.
- **O LLM e o mecanismo que você escolher.** OpenAI, Anthropic, Gemini, Mistral, Bedrock,
  Vertex AI e Ollama local, no Solr, no Elasticsearch ou no Lucene; troque por agente.
- **Seu conteúdo fica na sua infraestrutura.** Instalado por você, sob Apache 2.0;
  páginas, embeddings e logs de consulta ficam guardados na sua própria infraestrutura.
- **MCP + ferramentas nativas dos provedores.** Exponha a busca do AEM como servidor MCP;
  use a busca na web, a execução de código e o uso do computador de cada provedor.
- **Respostas que você audita.** Reranqueamento plugável, filtro de relevância, checagem
  de fundamentação e uma recusa determinística quando o site não tem a resposta.

## Demonstração ao vivo

Uma demonstração ao vivo roda sobre o WKND, o site de referência da Adobe, indexado do AEM
no site `wknd-publish` em https://turing-demo.viglet.org. Os links de resultados e citações
levam ao site público do WKND (wknd.site), que está em inglês.

## Links

- Página de busca para AEM: https://turing.viglet.org/br/aem-search/
- Documentação do conector AEM (Viglet Dumont, em inglês): https://dumont.viglet.org/docs/connectors/aem/
- Documentação (em inglês): https://turing.viglet.org/docs/
