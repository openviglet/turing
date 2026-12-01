/**
 * T1381: the title and description of each /br/ page, written for Portuguese searches,
 * by the English route's path. A route in BR_ROUTES with no entry here fails the build.
 */
export const PT_BR_META: Readonly<Record<string, Readonly<{ title: string; description: string }>>> = {
  "/": {
    title: "Viglet Turing · Busca corporativa com IA e agentes",
    description:
      "Plataforma open source de busca corporativa com IA: agentes, ferramentas, skills, MCP e RAG sobre o seu conteúdo, com navegação semântica, IA generativa e busca avançada numa só plataforma, instalada nos seus servidores.",
  },
  "/features/search/": {
    title: "Busca corporativa no Solr, Elasticsearch e Lucene | Viglet Turing",
    description:
      "Busca corporativa facetada, multilíngue e tolerante a erros no Solr, no Elasticsearch ou no Lucene embutido: uma API de consulta, esquema como código e ranqueamento híbrido de palavra-chave e vetor, tudo instalado nos seus servidores.",
  },
  "/features/ask/": {
    title: "RAG e chat com IA citando as fontes do seu conteúdo | Viglet Turing",
    description:
      "Geração aumentada por recuperação com citações no texto, reranqueamento plugável (LLM, cross-encoder ou Cohere), filtro de relevância, checagem de fundamentação e streaming por SSE. RAG auditável, nos seus servidores.",
  },
  "/features/automate/": {
    title: "Agentes de IA com ferramentas, skills, MCP e ferramentas nativas | Viglet Turing",
    description:
      "Agentes de IA que chamam ferramentas próprias, executam skills no padrão da Anthropic num sandbox Docker, se federam por MCP e usam as ferramentas nativas da OpenAI, Anthropic e Gemini, ligadas agente por agente. Instalado nos seus servidores.",
  },
  "/features/run/": {
    title: "Nos seus servidores, com o LLM que você escolher, open source | Viglet Turing",
    description:
      "Busca corporativa com IA na sua própria infraestrutura: OpenAI, Anthropic, Gemini, Bedrock, Ollama ou endpoints compatíveis com a OpenAI; Solr, Elasticsearch ou Lucene embutido; armazenamento plugável, multi-tenant e observável, com CLI e SDKs. Open source sob Apache 2.0.",
  },
  "/security/": {
    title: "Busca com IA e RAG nos seus servidores, com residência de dados | Viglet Turing",
    description:
      "Busca com IA, RAG e agentes nos seus servidores para setores regulados: conteúdo, embeddings e consultas ficam na sua rede e na sua região. Residência de dados por construção, SSO, segredos criptografados, o LLM que você escolher (inclusive modelos locais), Apache 2.0.",
  },
  "/migrate/": {
    title: "Saindo do Algolia ou do Elasticsearch? | Viglet Turing",
    description:
      "Migre do Algolia ou do Elasticsearch para o Viglet Turing: um mapa de conceitos, um caminho de importação em três passos (esquema como código, importação em lote, troca do SDK) e busca nos seus servidores, com dados e embeddings na sua própria infraestrutura.",
  },
  "/compare/": {
    title: "Viglet Turing vs Algolia, Coveo, Lucidworks, Elasticsearch e RAG feito em casa | Viglet Turing",
    description:
      "Uma comparação honesta do Viglet Turing com Algolia, Coveo, Lucidworks Fusion, Elasticsearch e uma stack de RAG feita com LangChain: matriz de recursos, Coveo vs Lucidworks, onde cada um vence e perguntas frequentes. Open source, nos seus servidores.",
  },
  "/aem-search/": {
    title: "Componente de busca para AEM e busca com IA no AEM | Viglet Turing",
    description:
      "Busca com IA e componente de busca para o Adobe Experience Manager (AEM 6.5 + Cloud Service): respostas com fontes em streaming, busca semântica e por palavra-chave, agentes, MCP, o LLM que você escolher, nos seus servidores. Demonstração ao vivo no site WKND da Adobe.",
  },
  "/persona/": {
    title: "Personas de IA · Dê à sua IA a voz da marca | Viglet Turing",
    description:
      "Dê aos seus agentes de IA uma voz de marca governada: vocabulário obrigatório e proibido garantido em duas camadas, fatos da marca ao vivo por MCP, avaliação de adequação do conteúdo ao público, Persona Match e pesquisa sintética com usuários. Defina uma vez, associe a qualquer agente e mantenha a voz ao trocar de LLM. Open source, nos seus servidores.",
  },
  "/wordpress/": {
    title: "Busca com IA para WordPress e WooCommerce | Viglet Turing",
    description:
      "Um plugin de WordPress que indexa posts, páginas e produtos do WooCommerce no Viglet Turing: busca enquanto se digita, filtros a partir de uma frase, respostas com fontes, um copiloto de compras e relatórios de busca. Veja a loja demo ou teste no navegador. Open source.",
  },
};
