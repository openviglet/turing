/**
 * T1381: the pages' copy in Brazilian Portuguese, piece by piece, each typed as its English
 * twin (content/pages.ts). Written for a Brazilian reader rather than word for word, with
 * the full product names and no universal or delivery-time claim. Links into the
 * documentation say "(em inglês)": the docs stay English.
 *
 * Icons, colours, slugs and addresses are the English pieces' own: only the words change.
 */
import * as en from "../en/pages";
import type { PagesContent } from "../pages";
import { withBase } from "@/lib/site-url";

/** An English list with its words replaced, item by item, its other fields kept. */
function words<T extends object>(english: readonly T[], pt: readonly Partial<T>[]): T[] {
  return english.map((item, i) => ({ ...item, ...pt[i] }));
}

export const ptBR: Partial<PagesContent> = {
  HERO: {
    eyebrow: "Open source · Apache 2.0 · Instalado nos seus servidores",
    title: "Busca corporativa, RAG com fontes e agentes de IA sobre o seu próprio conteúdo.",
    lead: "Busca com IA e respostas fundamentadas que você confere na fonte, no LLM que você escolher, com o índice na sua própria infraestrutura. Uma alternativa aberta ao Algolia, instalada por você, com IA de fábrica.",
    audience: "Para times de engenharia que precisam de busca e RAG em produção sem mandar seus dados para a nuvem de outra empresa.",
    demoHint: "Experimente: digite para buscar.",
    getStartedCta: "Primeiros passos (em inglês)",
    liveCta: "Veja respondendo, ao vivo",
    points: ["Seus dados ficam na sua infraestrutura", "O LLM que você escolher", "Respostas com fontes que você audita"],
  },
  PROVIDERS_SECTION: { heading: "Provedores de LLM e mecanismos de busca intercambiáveis" },
  PILLARS_SECTION: {
    learnMore: "Saiba mais",
    eyebrow: "Uma plataforma, quatro tarefas",
    title: "Busque. Pergunte. Automatize. Opere.",
    description:
      "A maioria dos times costura um mecanismo de busca, um pipeline de RAG e um framework de agentes. O Viglet Turing é os três, open source e instalado nos seus servidores.",
  },
  PILLARS: words(en.PILLARS, [
    {
      step: "Busque",
      title: "Busca de produção sobre o seu conteúdo",
      description:
        "Busca facetada, multilíngue e tolerante a erros de digitação no Solr, no Elasticsearch ou no Lucene, com campos declarados como código, números e moedas no formato de cada idioma e visibilidade da cobertura do índice.",
      tags: ["Facetas", "RRF híbrido", "Autocompletar", "i18n"],
    },
    {
      step: "Pergunte",
      title: "RAG e chat com respostas que você audita",
      description:
        "Geração aumentada por recuperação com reranqueamento plugável (LLM, cross-encoder ou Cohere) e um vector store embutido. As respostas chegam token a token, com citações no texto que levam ao trecho de origem, uma checagem opcional de fundamentação e uma recusa determinística quando o site não tem a resposta.",
      tags: ["RAG", "Reranqueamento", "Citações", "Fundamentação"],
    },
    {
      step: "Automatize",
      title: "Agentes com ferramentas, skills e MCP",
      description:
        "Agentes de IA configuráveis que chamam as suas ferramentas, executam skills no padrão da Anthropic num sandbox Docker e se federam entre servidores MCP. As ferramentas que cada provedor roda do lado dele (busca na web, execução de código, uso do computador, geração de imagens) são ligadas agente por agente.",
      tags: ["Tool calling", "Skills", "MCP", "Ferramentas nativas"],
    },
    {
      step: "Opere",
      title: "Nos seus servidores, com o LLM e os dados que você escolher",
      description:
        "Open source sob Apache 2.0. Escolha o LLM de cada agente (OpenAI, Anthropic, Google Gemini, AWS Bedrock, Ollama local, qualquer endpoint compatível com a OpenAI e outros), rode no Solr, no Elasticsearch ou no Lucene embutido e mantenha o seu próprio armazenamento. Multi-tenant e observável, na sua infraestrutura.",
      tags: ["Apache 2.0", "Self-hosted", "Multi-tenant", "LLMs plugáveis"],
    },
  ]),
  AUDIENCES_SECTION: {
    eyebrow: "Para quem é",
    title: "Uma plataforma, duas portas de entrada",
    description:
      "Adote de baixo para cima, como desenvolvedor, ou traga como uma camada de busca corporativa governada. O núcleo open source é o mesmo.",
  },
  AUDIENCES: words(en.AUDIENCES, [
    {
      eyebrow: "Para desenvolvedores",
      title: "Sua stack de busca, do npx à produção",
      body: "Open source e instalado por você, com SDKs que entram direto na sua aplicação.",
      points: [
        "Ambiente local com um comando: npx @viglet/turing-cli init",
        "SDK para React e SDK em JavaScript puro, sem dependências (headless)",
        "Traga o seu LLM e o seu mecanismo de busca",
        "Analytics de funil neutro, para o seu GA4, GTM, Segment ou Matomo, sem configuração",
        "Instale com um docker run. Sem conta, sem telemetria",
      ],
      primary: { label: "Primeiros passos (em inglês)", href: withBase("/docs/") },
      secondary: { label: "Experimente ao vivo", href: withBase("/#playground") },
    },
    {
      eyebrow: "Para empresas",
      title: "Busca com IA em produção na sua própria infraestrutura",
      body: "Para organizações reguladas, com muito conteúdo, que precisam controlar os próprios dados.",
      points: [
        "Seu conteúdo, embeddings e logs de consulta ficam guardados na sua própria infraestrutura",
        "Indexa páginas, Content Fragments e assets do DAM do Adobe Experience Manager (AEM 6.5 e AEM as a Cloud Service) na publicação, além de WordPress, bancos de dados e arquivos",
        "SSO, segredos criptografados e o provedor de LLM que você escolher (inclusive modelos totalmente locais)",
        "Respostas com fontes, auditáveis até a origem",
      ],
      primary: { label: "Busca com IA para AEM", href: withBase("/aem-search/") },
      secondary: { label: "Segurança e residência de dados", href: withBase("/security/") },
    },
  ]),
  COMPARISON_SECTION: {
    note: "Comparação geral, de 2026; confira os recursos atuais de cada fornecedor. “Faça você mesmo” = montar LangChain/LlamaIndex com um banco vetorial por conta própria.",
    migrateCta: "Vindo do Algolia ou do Elasticsearch?",
    compareCta: "Veja a comparação completa e o FAQ (em inglês)",
    eyebrow: "Por que o Viglet Turing",
    title: "O jeito open source de fazer busca com IA",
    description:
      "Um SaaS hospedado prende os seus dados na nuvem de outra empresa. Uma stack feita em casa é meses de código de cola. O Viglet Turing entrega as duas metades, instalado por você.",
  },
  COMPARISON_COLUMNS: {
    turing: "Viglet Turing",
    saas: "SaaS de busca hospedado",
    diy: "Faça você mesmo (LangChain + banco vetorial)",
  },
  COMPARISON: words(
    en.COMPARISON,
    [
      "Open source (Apache 2.0)",
      "Instalado por você: os dados ficam na sua infraestrutura",
      "Busca corporativa facetada",
      "RAG + reranqueamento plugável",
      "Respostas com fontes que você audita",
      "Agentes, ferramentas e skills de fábrica",
      "Ferramentas nativas dos provedores (busca na web, código, uso do computador)",
      "Provedor de LLM escolhido por agente",
      "Traga o seu próprio mecanismo de busca",
    ].map((feature) => ({ feature }))
  ).map((row) => ({
    ...row,
    // "yes" and "no" are drawn as icons; the other values are words to translate.
    ...Object.fromEntries(
      (["turing", "saas", "diy"] as const).map((k) => [
        k,
        { partial: "parcial", "build it": "construa você" }[row[k] as string] ?? row[k],
      ])
    ),
  })),
  SELF_HOST: {
    title: "Instale a plataforma inteira com um comando",
    lead: "Sem conta, sem ligação de vendas, sem dados saindo da sua infraestrutura. Não há nada para clonar nem compilar: a imagem do contêiner já está publicada num registro público. Baixe, rode, abra o console e indexe o seu primeiro site. Quer a stack completa (Solr, MariaDB, monitoramento)? Um arquivo",
    leadEnd: "pronto também vem no repositório.",
    points: [
      "Imagem de contêiner pronta: nada para clonar, nada para compilar",
      "Seu conteúdo e seus embeddings ficam guardados na sua rede. Sem plano SaaS, sem telemetria",
      "Aponte para um provedor de LLM suportado (ou um modelo local) e para o seu próprio Solr, Elasticsearch ou Lucene embutido",
    ],
    eyebrow: "Rode você mesmo",
    quickStartCta: "Guia rápido (em inglês)",
    demoCta: "Experimente a demonstração",
    securityCta: "Residência de dados para setores regulados",
  },
  STATS: [
    { value: "Apache 2.0", label: "Open source, sem custo de licença" },
    { value: "8 provedores de LLM", label: "Mais qualquer endpoint compatível com a OpenAI" },
    { value: "3 mecanismos", label: "Solr · Elasticsearch · Lucene" },
    { value: "Agentes + RAG", label: "Ferramentas · Skills · MCP" },
  ],
  DEPTH_LINKS: {
    eyebrow: "Para ir mais fundo",
    title: "Os detalhes estão em páginas próprias",
    description: "Cada um destes temas tem uma página. Escolha a que responde a sua próxima pergunta.",
    cards: {
      how: {
        title: "Como ele responde a uma pergunta",
        body: "Recupera dos seus sites, reranqueia, responde com citações no texto e recusa quando as fontes não sustentam uma resposta.",
        links: ["RAG, passo a passo (em inglês)"],
      },
      developers: {
        title: "Leve para o seu front-end",
        body: "O playground acima roda no @viglet/turing-sdk, o SDK em JavaScript sem dependências. Hooks e componentes para React estão no @viglet/turing-react-sdk.",
        links: ["SDK JavaScript (em inglês)", "React SDK"],
      },
      nativeTools: {
        title: "Agentes, ferramentas, skills e MCP",
        body: "Os agentes chamam as suas ferramentas, executam skills num sandbox, usam as ferramentas do provedor do seu modelo e falam o Model Context Protocol.",
        links: ["Automatize"],
      },
      cli: {
        title: "Publique agentes pelo terminal",
        body: "A CLI turing cria um projeto, sobe um ambiente local, publica agentes, fluxos e ferramentas e roda suítes de avaliação no CI.",
        links: ["Referência da CLI (em inglês)"],
      },
      marketplace: {
        title: "Comece de um exemplo funcionando",
        body: "Três sites de busca de exemplo, cada um com os próprios dados e front-end.",
      },
    },
  },
  CTA_SECTION: {
    title: "Tenha a sua própria stack de busca com IA",
    body: "Open source, instalado nos seus servidores e compatível com o provedor de LLM que você escolher, modelos locais incluídos. Suba a plataforma inteira com um comando e entregue respostas de IA com fontes sobre o seu próprio conteúdo, com o índice guardado na sua infraestrutura.",
    docsCta: "Leia a documentação (em inglês)",
    tryCta: "Experimente ao vivo",
  },
  NATIVE_TOOLS_SECTION: {
    note: "Ligadas só por escolha, com uma liberação em dois níveis, para que os agentes que você já tem não mudem. Disponibilidade por provedor na versão 2026.3.",
    eyebrow: "Ferramentas nativas dos provedores",
    title: "Ligue as ferramentas que o seu modelo já tem",
    description:
      "A OpenAI, a Anthropic e o Gemini oferecem ferramentas que rodam na infraestrutura deles. O Viglet Turing as conecta ao ciclo do agente (por escolha, agente por agente, sem código de cola e sem crawler extra) e leva as citações delas para os mesmos chips de fonte da sua própria busca.",
    agentsCta: "Veja como os agentes as usam",
  },
  NATIVE_TOOLS: words(en.NATIVE_TOOLS, [
    {
      name: "Busca na web e grounding",
      description:
        "O modelo busca na web ao vivo (e usa o grounding do Google no Gemini) e fundamenta a resposta. As citações aparecem nos mesmos chips de fonte do seu próprio RAG.",
    },
    {
      name: "Execução de código",
      description:
        "Um sandbox Python gerenciado roda ao lado do seu próprio interpretador de código, para gráficos, tratamento de dados e respostas calculadas, exibidos na resposta.",
    },
    {
      name: "Uso do computador",
      description:
        "Um ciclo de capturas de tela e ações em vários turnos, atrás de um driver plugável. O modelo navega e opera uma interface para concluir uma tarefa, com o mesmo contrato nos três fornecedores.",
    },
    {
      name: "Busca de URL / web fetch",
      description:
        "O modelo lê uma URL ou um PDF citado no prompt direto na infraestrutura do provedor, sem crawler do Viglet Turing no caminho.",
    },
    {
      name: "Geração de imagens",
      description:
        "As imagens são geradas dentro da resposta como data URIs autocontidas, sem um endpoint de artefatos separado para hospedar.",
    },
    {
      name: "Busca em arquivos",
      description:
        "Recuperação sobre um vector store hospedado pelo provedor, disponível como ferramenta pronta ao lado da busca do próprio Viglet Turing.",
    },
  ]),
  FEATURE_PAGE: {
    faqTitle: "Perguntas que os times fazem",
    goDeeper: "Para ir mais fundo",
    exploreTitle: "Conheça o resto da plataforma",
    learnMore: "Saiba mais",
  },
  FEATURE_DETAILS: {
    search: {
      ...en.FEATURE_DETAILS.search,
      eyebrow: "Busque",
      title: "Busca corporativa de produção sobre o seu próprio conteúdo",
      lede: "Busca facetada, multilíngue e tolerante a erros de digitação no mecanismo que você já opera (Apache Solr, Elasticsearch ou um índice Lucene embutido), atrás de uma única API de consulta. O índice e os logs de consulta ficam na sua infraestrutura.",
      sections: [
        {
          title: "Uma API de consulta, três mecanismos",
          body: "Aponte cada site de busca para o Solr, o Elasticsearch ou o índice Lucene embutido e consulte todos pela mesma API REST. Troque de mecanismo por site sem mexer no front-end; a camada de plugins de busca absorve a diferença.",
        },
        {
          title: "Facetada, multilíngue e tolerante a erros",
          body: "Facetas, analisadores por idioma (inglês, português, espanhol, catalão), autocompletar, correção ortográfica e números e moedas no formato de cada idioma vêm de fábrica.",
        },
        {
          title: "Esquema como código",
          body: "Descreva os campos de um site num manifesto versionado e envie com um POST. O Viglet Turing ajusta o esquema em produção para bater com ele, com um planejador de diferenças que aponta mudanças incompatíveis antes de aplicá-las. Ainda sem esquema? Gere um rascunho a partir de documentos de exemplo.",
        },
        {
          title: "Ranqueamento híbrido que funde palavra-chave e vetor",
          body: "Ative o ranqueamento híbrido e o Viglet Turing reordena os resultados com Reciprocal Rank Fusion sobre o BM25 e os vetores do site, para que as correspondências semânticas subam e as exatas continuem contando.",
        },
        {
          title: "Cobertura à vista",
          body: "Uma visão de cobertura mostra que porcentagem dos documentos de fato preenche cada campo, para você notar um catálogo indexado pela metade antes dos seus usuários.",
        },
      ],
      code: { ...en.FEATURE_DETAILS.search.code!, caption: "Busca num site com facetas, paginação e idioma" },
      docs: { ...en.FEATURE_DETAILS.search.docs, label: "Documentação de busca e conectores (em inglês)" },
      demo: { ...en.FEATURE_DETAILS.search.demo!, label: "Experimente uma demonstração facetada" },
      faq: [
        {
          q: "Preciso de Solr ou Elasticsearch para começar?",
          a: "Não. Um site pode usar o índice Lucene embutido, que roda dentro do Viglet Turing, então um único contêiner já é uma stack de busca funcionando. Mova o site para o Solr ou o Elasticsearch depois; a API de consulta e o seu front-end continuam os mesmos.",
        },
        {
          q: "Como funciona o ranqueamento híbrido de palavra-chave e vetor?",
          a: "Ele é ativado site a site. Com o ranqueamento híbrido ligado, o Viglet Turing roda a consulta por palavra-chave e uma consulta vetorial sobre os embeddings do próprio site e junta as duas listas com Reciprocal Rank Fusion. Os sites que o deixam desligado mantêm o ranqueamento por palavra-chave.",
        },
        {
          q: "Consigo manter meus sinônimos ao sair do Algolia?",
          a: "Sim. Os sinônimos são nativos, aplicados na consulta e não pedem reindexação, e o admin importa uma exportação de sinônimos do Algolia. Sinônimos de várias palavras, como \"home office\", se expandem como frases.",
        },
        {
          q: "Como defino os campos de um site?",
          a: "Escreva-os num manifesto versionado e envie com um POST. O Viglet Turing planeja a mudança, mostra o que quebraria e ajusta o esquema em produção. Sem esquema ainda, ele pode rascunhar um manifesto a partir de documentos de exemplo para você revisar.",
        },
      ],
      related: {
        ...en.FEATURE_DETAILS.search.related,
        label: "Vindo do Algolia ou do Elasticsearch? (em inglês)",
        body: "Mapa de conceitos, um caminho de importação em três passos e o que muda no seu front-end.",
      },
    },
    ask: {
      ...en.FEATURE_DETAILS.ask,
      eyebrow: "Pergunte",
      title: "RAG e chat com respostas que você audita",
      lede: "Geração aumentada por recuperação, fundamentada no seu conteúdo. Cada resposta chega com citações no texto que levam ao trecho exato de origem. Filtros de relevância, uma checagem opcional de fundamentação e uma recusa determinística cobrem o caso em que a resposta não está nos seus dados.",
      sections: [
        {
          title: "Respostas fundamentadas, com citações de verdade",
          body: "Os metadados da recuperação vão até o fim: cada trecho citado leva fonte, título, URL e pontuação até a interface como chips de fonte, e o leitor clica para ver o trecho que o modelo usou. Funciona com todos os provedores suportados, porque as citações vêm da sua recuperação e não da API de citações de um fornecedor.",
        },
        {
          title: "Reranqueamento plugável",
          body: "Escolha o reranqueador que cabe no seu orçamento: um LLM, um cross-encoder local ou um serviço gerenciado como o Cohere. Todos ficam atrás de uma interface que falha aberta, então uma queda do reranqueador não derruba a busca.",
        },
        {
          title: "Filtro de relevância e recusa honesta",
          body: "Um piso de similaridade configurável descarta correspondências fracas. Quando nada passa, o chat responde, no idioma do visitante, que o assunto não é tratado ali, sem chamar o LLM.",
        },
        {
          title: "Checagem opcional de fundamentação",
          body: "Ligue uma auditoria de fidelidade depois da geração, e toda resposta que a checagem não sustenta ganha um aviso de baixa confiança.",
        },
        {
          title: "Vector store embutido e respostas em streaming",
          body: "Use o vector store KNN do Lucene embutido ou os vetores do seu mecanismo, fundidos com a busca por palavra-chave via RRF. As respostas chegam token a token por SSE.",
        },
      ],
      code: { ...en.FEATURE_DETAILS.ask.code!, caption: "Uma resposta fundamentada e com fontes, em streaming, com o React SDK" },
      docs: { ...en.FEATURE_DETAILS.ask.docs, label: "Documentação de RAG e chat (em inglês)" },
      faq: [
        {
          q: "De onde vêm as citações?",
          a: "Da sua própria recuperação, não de um recurso de citação de um fornecedor de modelos. Cada trecho que a resposta usou leva fonte, título, URL e pontuação até a interface, então as citações funcionam igual com todos os provedores de LLM suportados.",
        },
        {
          q: "O que acontece quando a resposta não está no meu conteúdo?",
          a: "Se nenhum trecho passa do piso de similaridade, o chat responde que o assunto não é tratado ali, no idioma do visitante, sem chamar o LLM. Um modo de fundamentação estrita impede que o agente responda fora do conteúdo recuperado.",
        },
        {
          q: "Dá para fazer RAG sem embeddings?",
          a: "Sim, para conteúdo estruturado. No modo sem vetores, a pergunta vira filtros sobre os campos que você declarou e é respondida com citações dos registros encontrados, sem embeddings para calcular ou guardar.",
        },
        {
          q: "Quais reranqueadores posso usar?",
          a: "Um reranqueador por LLM, um cross-encoder local ou o reranqueador gerenciado do Cohere. Eles ficam atrás de uma interface que falha aberta: se o reranqueador cair, os resultados voltam na ordem da recuperação em vez de falhar.",
        },
      ],
      related: {
        ...en.FEATURE_DETAILS.ask.related,
        label: "Viglet Turing vs uma stack de RAG feita com LangChain (em inglês)",
        body: "O que você teria de construir e operar por conta própria, lado a lado com Algolia, Coveo e Elasticsearch.",
      },
    },
    automate: {
      ...en.FEATURE_DETAILS.automate,
      eyebrow: "Automatize",
      title: "Agentes com ferramentas, skills, MCP e ferramentas nativas dos provedores",
      lede: "Agentes de IA configuráveis que chamam as suas ferramentas, executam skills no padrão da Anthropic num sandbox Docker e se federam entre servidores MCP. As ferramentas que cada provedor roda do lado dele podem ser ligadas agente por agente.",
      sections: [
        {
          title: "Suas ferramentas, sua lógica",
          body: "Defina ferramentas em Groovy, com auxiliares para chamadas HTTP, busca no próprio Viglet Turing e slots da conversa. As ferramentas recarregam a quente e são testadas no admin sem reiniciar nada.",
        },
        {
          title: "Skills no padrão da Anthropic, num sandbox",
          body: "Coloque uma pasta de skill (SKILL.md + scripts) e o Viglet Turing a executa num sandbox Docker isolado, com revelação progressiva. É o mesmo formato de skill que o Claude usa, rodando sobre um workspace por conversa.",
        },
        {
          title: "MCP nos dois sentidos",
          body: "Conecte os agentes a servidores Model Context Protocol (com federação entre fornecedores) e exponha a busca do Viglet Turing como servidor MCP, para que um cliente compatível com MCP consulte o seu conteúdo.",
        },
        {
          title: "Interpretador de código e fluxos de conversa de fábrica",
          body: "Rode Python num sandbox protegido (nativo ou Docker) e orquestre conversas de várias etapas com uma DSL declarativa de fluxos, com slots, captura de formulários, testes A/B e transferência para um humano.",
        },
      ],
      code: { ...en.FEATURE_DETAILS.automate.code!, caption: "Crie, rode e publique um agente com a CLI" },
      docs: { ...en.FEATURE_DETAILS.automate.docs, label: "Documentação de agentes, ferramentas e skills (em inglês)" },
      faq: [
        {
          q: "Qual a diferença entre uma ferramenta e uma skill?",
          a: "Uma ferramenta é uma função que o agente chama, escrita em Groovy e executada no próprio processo. Uma skill é uma pasta (um SKILL.md com scripts) que o agente descobre e executa num sandbox Docker isolado, no mesmo formato que o Claude usa.",
        },
        {
          q: "Uma aplicação que já usa a OpenAI consegue falar com um agente do Viglet Turing?",
          a: "Sim, pelo gateway compatível com a OpenAI, depois de ativado. Aponte a URL base da aplicação para o Viglet Turing e peça o modelo turing-agent:<id>; o agente responde com o próprio prompt, ferramentas e fundamentação.",
        },
        {
          q: "Um agente mantém a voz da nossa marca ao trocar de provedor de LLM?",
          a: "Associe uma persona a ele. Ela carrega o vocabulário obrigatório e o proibido e os fatos da marca, e continua com o agente quando você troca o LLM.",
        },
        {
          q: "As ferramentas do lado do provedor pedem código?",
          a: "Não. Busca na web, leitura de URLs, execução de código e uso do computador são ligados agente por agente, depois que um admin os habilita na instância do modelo.",
        },
      ],
      related: {
        ...en.FEATURE_DETAILS.automate.related,
        label: "Personas de IA: dê aos seus agentes a voz da marca (em inglês)",
        body: "Vocabulário governado, fatos da marca ao vivo por MCP e avaliação de adequação do conteúdo ao público.",
      },
    },
    run: {
      ...en.FEATURE_DETAILS.run,
      eyebrow: "Opere",
      title: "Nos seus servidores, com o LLM e os dados que você escolher",
      lede: "Open source sob Apache 2.0. Escolha o provedor de LLM de cada agente, rode no Solr, no Elasticsearch ou no Lucene embutido e mantenha o seu próprio armazenamento. Multi-tenant e observável, na sua própria infraestrutura.",
      sections: [
        {
          title: "Traga o seu provedor de LLM",
          body: "OpenAI, Anthropic Claude, Google Gemini (SDK nativo ou compatível com a OpenAI), Mistral, Cohere, AWS Bedrock, Google Vertex AI, modelos locais no Ollama e endpoints compatíveis com a OpenAI, atrás de uma única interface de provedores plugável. Troque de provedor por agente; as chaves de API ficam guardadas criptografadas.",
        },
        {
          title: "Traga o seu mecanismo de busca e o seu armazenamento",
          body: "Rode no Apache Solr, no Elasticsearch ou no Lucene embutido, e guarde os arquivos no MinIO, no sistema de arquivos ou em lugar nenhum. O Viglet Turing roda na infraestrutura que você já opera.",
        },
        {
          title: "Multi-tenant desde a concepção",
          body: "Isole tenants atrás de um único realm de identidade, com infraestrutura de cada tenant, liberado por uma feature flag para que uma instalação de um só tenant continue simples.",
        },
        {
          title: "Observável e operável",
          body: "O Viglet Turing expõe métricas Micrometer, analytics de chat e conversão, medidores de acerto de cache e percentis de latência por ferramenta.",
        },
        {
          title: "Meça o funil na stack de analytics que você já usa",
          body: "As métricas do servidor dizem que a plataforma está saudável; o SDK diz o que os seus usuários fazem. Ele emite um evento neutro para cada etapa do funil: consulta, sem resultados, clique num resultado, início de chat, conversão e abandono. Um destino para GA4 / Google Tag Manager detecta o gtag / dataLayer que a sua página já carrega (Adobe Edge Delivery Services incluído), então funciona sem configuração extra, e uma saída genérica cobre Segment, Matomo ou Plausible. A sessão é costurada entre as superfícies, ligando um lead do chat à busca que o originou. É a sua própria tag, na sua página, então você decide o que é coletado.",
        },
        {
          title: "Ferramentas para desenvolvedores",
          body: "Uma CLI sem dependências (init / dev / deploy / eval / logs), SDKs oficiais para React e JavaScript puro e suítes de avaliação em YAML para barrar no CI mudanças de agentes e prompts.",
        },
      ],
      code: { ...en.FEATURE_DETAILS.run.code!, caption: "Configuração de armazenamento e provedores plugáveis (application.yaml)" },
      docs: { ...en.FEATURE_DETAILS.run.docs, label: "Documentação de implantação e configuração (em inglês)" },
      faq: [
        {
          q: "Como rodo o Viglet Turing na minha máquina?",
          a: "Com um comando: docker run -p 2700:2700 ghcr.io/openviglet/turing, e abra o console na porta 2700. Um arquivo docker compose no repositório sobe a stack completa, com Solr, MariaDB e monitoramento.",
        },
        {
          q: "Ele roda sem nenhum LLM na nuvem?",
          a: "Sim. Aponte os agentes para modelos locais no Ollama ou para um servidor compatível com a OpenAI dentro da sua rede, e nada no caminho da resposta passa por fora dela.",
        },
        {
          q: "O multi-tenant vem ligado?",
          a: "Não. Ele fica atrás de uma feature flag, então uma instalação de um só time continua sendo uma só aplicação. Ligue-o para isolar tenants atrás de um realm de identidade.",
        },
        {
          q: "Como barro mudanças de prompts e agentes?",
          a: "Escreva suítes de avaliação em YAML e rode-as com o comando eval da CLI no CI, para que uma mudança que piora as respostas quebre o build antes de ir ao ar.",
        },
      ],
      related: {
        ...en.FEATURE_DETAILS.run.related,
        label: "Segurança e residência de dados (em inglês)",
        body: "Por que instalar nos seus servidores remove a fronteira do fornecedor, e as perguntas que times regulados fazem primeiro.",
      },
    },
  },
  SECURITY_PAGE: {
    eyebrow: "Residência de dados para setores regulados",
    title: "Busca com IA e RAG nos seus servidores: o seu conteúdo fica na sua própria infraestrutura",
    description:
      "Um SaaS de busca pede que você confie nos selos de conformidade dele com o seu conteúdo e as consultas dos seus usuários. O Viglet Turing é instalado por você: o índice e os dados ficam guardados na sua infraestrutura, então a segurança herda os controles que você já opera. Open source, com o LLM que você escolher (modelos locais incluídos), na sua região.",
    docsCta: "Documentação de implantação e segurança (em inglês)",
    selfHostCta: "Instale com um comando",
    boundaryTitle: "Não confie na fronteira de um fornecedor. Elimine-a",
    boundaryBody:
      "A papelada de SOC 2 e LGPD existe porque um fornecedor hospedado guarda os seus dados. Quando você instala o sistema, essa fronteira desaparece: o seu conteúdo, os embeddings e os logs de consulta ficam dentro da conta, da região e dos controles que você já opera. Nada é transferido, e nada precisa ser auditado com base na palavra de outra empresa.",
    pointsTitle: "Como o Viglet Turing deixa o controle com você",
    pointsLead: "O que o software faz, e o que você pode conferir no código.",
    faqTitle: "Perguntas sobre residência de dados",
    faqLead: "O que times de setores regulados perguntam antes de colocar busca com IA sobre o seu conteúdo.",
    scopeTitle: "O que instalar nos seus servidores significa para a sua conformidade",
    scopeBody:
      "O Viglet Turing é um software que você roda, não um serviço que nós operamos, então ele não tem um relatório SOC 2 próprio para lhe entregar, e não precisa de um. Implantado no seu ambiente, ele roda sob as certificações, os controles de rede, os logs e as garantias de residência de dados que a sua infraestrutura já tem. A trilha de auditoria fica com você; o código continua aberto para que o seu time confira cada afirmação desta página.",
    scopeList: [
      "Instalado por você, sob Apache 2.0",
      "Conteúdo, embeddings e logs de consulta ficam nos seus servidores",
      "Traga o seu LLM, ou rode tudo localmente",
      "Sem telemetria, sem envio de dados para fora",
    ],
    aemCta: "Veja no AEM (em inglês)",
    compareCta: "Compare as alternativas (em inglês)",
  },
  SECURITY_POINTS: words(en.SECURITY_POINTS, [
    {
      title: "Seus dados ficam guardados na sua própria infraestrutura",
      body: "O Viglet Turing é instalado por você. Conteúdo indexado, embeddings e logs de consulta ficam na sua própria infraestrutura. Nenhum plano SaaS os coleta e nenhuma telemetria os envia para fora. Prompts e trechos recuperados vão só para o provedor de modelo que você configurar, ou para lugar nenhum com um modelo local.",
    },
    {
      title: "Residência de dados por construção",
      body: "Você roda o sistema, então os seus dados ficam na região e na conta que você já controla. Não há adendo de tratamento de dados para negociar nem transferência internacional para analisar.",
    },
    {
      title: "SSO e segredos criptografados",
      body: "Coloque o console de administração atrás do seu provedor de identidade, com single sign-on OIDC (baseado em Keycloak). Chaves de API e credenciais dos provedores ficam guardadas criptografadas.",
    },
    {
      title: "Mantenha até o LLM dentro de casa",
      body: "Rode modelos totalmente locais (Ollama) ou um endpoint compatível com a OpenAI dentro da sua rede, para que prompts e conteúdo não cheguem a um provedor de modelos de terceiros.",
    },
    {
      title: "Auditável e open source",
      body: "Cada linha está sob Apache 2.0. O seu time de segurança pode ler o que o sistema faz, fixar uma versão e compilá-lo por conta própria.",
    },
    {
      title: "Pouca superfície de ataque",
      body: "Proteção contra CSRF, uma superfície pública de busca e chat só de leitura, com toda escrita e todo endpoint de administração atrás de autenticação, e execução de código e skills em sandbox (Docker).",
    },
  ]),
  SECURITY_FAQ: [
    {
      q: "Existe uma plataforma de agentes de IA que preserve a residência de dados?",
      a: "Sim. O Viglet Turing é instalado por você, então o índice de busca, os embeddings, as conversas dos agentes e os logs de consulta ficam na infraestrutura e na região em que você o implanta. Agentes, ferramentas, skills e servidores MCP rodam dentro dessa implantação, e um agente só chama um serviço externo que você configurar.",
    },
    {
      q: "Que LLM um setor regulado deve usar quando a residência de dados é exigida?",
      a: "O Viglet Turing não é um provedor de inferência; ele deixa você escolher um por agente. Mantenha os prompts dentro de casa com um modelo local pelo Ollama ou um endpoint compatível com a OpenAI que você hospede, ou use um provedor de nuvem que você possa fixar numa região, como o AWS Bedrock ou o Google Vertex AI. Trocar de provedor não muda onde ficam o seu conteúdo e o seu índice.",
    },
    {
      q: "Dá para rodar RAG e busca com IA sem mandar conteúdo para a nuvem de um fornecedor?",
      a: "Sim. Os conectores indexam o seu conteúdo no Solr, no Elasticsearch ou num índice Lucene embutido nos seus servidores, e a recuperação, o ranqueamento e as citações acontecem ali. Com um modelo local, nada no caminho da resposta passa por fora da sua rede.",
    },
    {
      q: "O Viglet Turing envia telemetria ou dados de uso para a Viglet?",
      a: "Não. Não há telemetria nem envio de dados para fora. O código está sob Apache 2.0, então o seu time de segurança pode lê-lo, fixar uma versão e compilá-lo por conta própria.",
    },
    {
      q: "O Viglet Turing tem certificação SOC 2 ou adequação à LGPD?",
      a: "O Viglet Turing é um software que você roda, não um serviço que nós operamos, então não há ambiente hospedado para certificar. Implantado no seu ambiente, ele roda sob as certificações, os controles de rede e os termos de tratamento de dados que a sua infraestrutura já tem.",
    },
  ],
  MIGRATE_PAGE: {
    commandTitle: "Aponte para o seu índice em produção",
    commandBody:
      "lê os mappings do Elasticsearch ou as configurações do Algolia, transforma tudo num esquema do Viglet Turing e transfere os registros num só passo. E é cauteloso por concepção:",
    mapTitle: "Tudo de que você depende vem junto",
    mapLead:
      "Os conceitos se correspondem quase um a um. Onde um recurso hospedado é pago, beta ou preso ao fornecedor, o Viglet Turing traz o equivalente de fábrica, no mecanismo de busca que você já opera.",
    mapNote: "Mapeamento geral, de 2026; confira os recursos atuais de cada fornecedor.",
    outcomesTitle: "E você sai ganhando",
    dataTitle: "E os seus dados ficam na sua própria infraestrutura",
    dataBody:
      "Um SaaS hospedado guarda o seu índice, e cada vez mais as consultas dos seus usuários, na nuvem de outra empresa. O Viglet Turing roda no seu próprio hardware: documentos, embeddings e logs de consulta ficam onde estão.",
    eyebrow: "Migre para o Viglet Turing",
    title: "Sair do Algolia ou do Elasticsearch é um comando",
    description:
      "Mantenha a busca facetada e tolerante a erros de que o seu time depende, acrescente RAG, chat com fontes e agentes, e rode tudo na sua própria infraestrutura. Sem reescrever, sem aprisionamento, sem cobrança por registro.",
    guideCta: "Leia o guia de migração (em inglês)",
    tryCta: "Experimente ao vivo",
    keepList: [
      "Instalado por você, sob Apache 2.0",
      "Conteúdo e embeddings ficam nos seus servidores",
      "Traga o seu LLM e o seu mecanismo de busca",
      "Sem cobrança por registro ou por busca",
    ],
  },
  MIGRATION_COLUMNS: { ...en.MIGRATION_COLUMNS, concept: "Conceito" },
  MIGRATION_MAP: words(en.MIGRATION_MAP, [
    { concept: "Onde os documentos ficam", algolia: "Índice", elastic: "Índice", turing: "Site de Navegação Semântica (SN)" },
    {
      concept: "Um registro",
      algolia: "Registro (objeto JSON)",
      elastic: "Documento (_source)",
      turing: "Documento, indexado por REST ou por um conector",
    },
    {
      concept: "Esquema e configuração de campos",
      algolia: "Configurações do índice (searchableAttributes…)",
      elastic: "Mappings",
      turing: "Manifesto de campos como código (POST /api/sn/manifest)",
    },
    { concept: "Facetas", algolia: "attributesForFaceting", elastic: "Agregações", turing: "Campos de faceta nativos, sem DSL de consulta extra" },
    { concept: "Tolerância a erros de digitação", algolia: "typoTolerance", elastic: "Consultas fuzzy", turing: "Tolerância a erros e correção ortográfica de fábrica" },
    { concept: "Sinônimos", algolia: "API de sinônimos", elastic: "Filtro de sinônimos", turing: "Sinônimos do mecanismo (Solr / Elasticsearch)" },
    {
      concept: "Busca semântica / vetorial",
      algolia: "NeuralSearch (adicional pago)",
      elastic: "kNN sobre dense_vector",
      turing: "KNN no Lucene embutido ou os vetores do seu mecanismo, fundidos por RRF híbrido",
    },
    {
      concept: "Ajuste de relevância",
      algolia: "Ranqueamento customizado + desempate",
      elastic: "BM25 + function_score",
      turing: "BM25 + RRF híbrido opcional (palavra-chave + vetor)",
    },
    {
      concept: "Respostas de IA sobre o seu conteúdo",
      algolia: "Ask AI (beta hospedado)",
      elastic: "ELSER + a sua própria cola com um LLM",
      turing: "RAG, chat com fontes e agentes de fábrica",
    },
    {
      concept: "Interface do front-end",
      algolia: "InstantSearch.js / React",
      elastic: "Construa você (elasticsearch-js)",
      turing: "React SDK + SDK em JavaScript puro sem dependências (headless)",
    },
    { concept: "API de consulta", algolia: "API de busca hospedada", elastic: "DSL _search", turing: "POST /api/sn/{site}/search no seu servidor" },
    {
      concept: "Hospedagem e residência de dados",
      algolia: "SaaS totalmente hospedado",
      elastic: "Elastic Cloud ou gerenciado por você",
      turing: "Instalado por você: conteúdo e embeddings guardados na sua infraestrutura",
    },
  ]),
  MIGRATION_OUTCOMES: [
    {
      title: "A mesma busca, com ranqueamento híbrido",
      body: "Facetas, tolerância a erros e sinônimos vêm junto, com ranqueamento híbrido de palavra-chave e vetor por cima.",
    },
    {
      title: "Respostas de IA, sem código de cola",
      body: "RAG, chat com fontes e agentes sobre o seu próprio conteúdo vêm de fábrica, sem nada para montar ou hospedar à parte.",
    },
    {
      title: "Seu front-end quase não muda",
      body: "Troque o InstantSearch ou o elasticsearch-js pelo SDK para React ou pelo SDK em JavaScript puro, sem dependências. A mesma interface, na sua infraestrutura.",
    },
  ],
  MIGRATION_CLI_CODE: { ...en.MIGRATION_CLI_CODE, caption: "Esquema e registros vão juntos" },
  MIGRATION_CLI_FEATURES: [
    {
      title: "Confira antes de se comprometer",
      body: "--dry-run mostra o esquema que o Viglet Turing derivou. Nada é gravado até você aprovar.",
    },
    {
      title: "Prove a paridade, depois troque",
      body: "compare reexecuta as suas consultas reais nos dois mecanismos e mostra a diferença de relevância.",
    },
    {
      title: "Ajuste os campos no caminho",
      body: "--overrides-file renomeia, muda o tipo ou descarta qualquer campo, e o seu índice de origem continua intacto.",
    },
  ],
  COMPARE_PAGE: {
    matrixTitle: "Uma plataforma, medida contra as alternativas",
    matrixLead:
      "Um SaaS hospedado prende os seus dados na nuvem de outra empresa. Um mecanismo cru ou uma stack feita em casa são meses de código de aplicação. O Viglet Turing entrega busca de produção e IA auditável num só produto implantável.",
    matrixNote:
      "Comparação geral, de 2026; confira os recursos atuais de cada fornecedor. “Faça você mesmo” = montar LangChain/LlamaIndex com um banco vetorial por conta própria.",
    portalTitle: "Coveo vs Lucidworks Fusion, e a opção open source",
    portalLead:
      "O Coveo é um SaaS gerenciado, cobrado por consulta; o Lucidworks Fusion é licenciado, baseado em Solr e roda no seu perímetro. Veja onde cada um está, com o Viglet Turing ao lado.",
    postLink: "Coveo vs. Lucidworks Fusion (e uma opção open source), em inglês",
    vendorsTitle: "Onde cada alternativa vence, e onde o Viglet Turing se encaixa",
    vendorsLead: "A versão justa. Cada uma é uma ferramenta forte; a questão é quais concessões combinam com o seu time.",
    shines: "Onde se destaca",
    fits: "Onde o Viglet Turing se encaixa",
    faqTitle: "Perguntas frequentes",
    faqLead: "As objeções que vale levantar antes de se comprometer, com respostas diretas.",
    ctaTitle: "Veja com o seu próprio conteúdo",
    ctaBody:
      "Instale sob Apache 2.0, traga o seu LLM e o seu mecanismo de busca, e mantenha cada documento na sua infraestrutura.",
    eyebrow: "Como o Viglet Turing se compara",
    title: "Viglet Turing vs Algolia, Coveo, Lucidworks, Elasticsearch e RAG feito em casa",
    description:
      "Onde cada alternativa vence, e onde cabe uma plataforma open source, instalada por você, para busca, RAG e agentes. O Viglet Turing roda no mecanismo que você já opera, mantém os seus dados na sua infraestrutura e está sob Apache 2.0.",
    tryCta: "Experimente ao vivo",
    migrateCta: "Vindo do Algolia ou do Elastic?",
    getStartedCta: "Primeiros passos (em inglês)",
    postLead: "Preço, residência de dados, conectores e RAG em mais detalhe:",
  },
  COMPARE_COLUMNS: { ...en.COMPARE_COLUMNS, diy: "Faça você mesmo (LangChain + banco vetorial)" },
  COMPARE_MATRIX: words(
    en.COMPARE_MATRIX,
    [
      "Open source (Apache 2.0)",
      "Instalado por você: os dados ficam na sua infraestrutura",
      "Busca facetada e tolerante a erros",
      "Analisadores multilíngues de fábrica",
      "Busca vetorial / semântica",
      "Híbrido palavra-chave + vetor (RRF)",
      "RAG com respostas citando as fontes",
      "Reranqueamento plugável (LLM / cross-encoder / Cohere)",
      "Agentes, ferramentas e skills de fábrica",
      "Servidor e cliente MCP",
      "Ferramentas nativas dos provedores (busca na web, código, uso do computador)",
      "Traga o seu próprio LLM",
      "Traga o seu próprio mecanismo de busca",
      "Conectores corporativos prontos",
      "Modelo de preço",
    ].map((capability) => ({ capability }))
  ).map((row) => {
    // "yes" and "no" are drawn as icons; the other values are words to translate.
    const pt: Record<string, string> = {
      partial: "parcial",
      "build it": "construa você",
      "paid add-on": "adicional pago",
      "hosted beta": "beta hospedado",
      "built-in ML": "ML embutido",
      "you wire it": "você conecta",
      "n/a": "n/a",
      "free / self-host": "gratuito / nos seus servidores",
      "per-record + per-search": "por registro + por busca",
      "enterprise subscription": "assinatura corporativa",
      "infra / Elastic Cloud": "infraestrutura / Elastic Cloud",
      "infra + build time": "infraestrutura + tempo de construção",
    };
    const t = (v: string) => pt[v] ?? v;
    return { ...row, turing: t(row.turing), algolia: t(row.algolia), coveo: t(row.coveo), elastic: t(row.elastic), diy: t(row.diy) };
  }),
  COVEO_LUCIDWORKS_MATRIX: [
    {
      capability: "Modelo",
      coveo: "SaaS (totalmente gerenciado)",
      lucidworks: "Licença + infraestrutura (nos seus servidores ou na nuvem)",
      turing: "Open source (Apache 2.0)",
    },
    { capability: "Preço", coveo: "Por consulta / por usuário", lucidworks: "Licença + infraestrutura", turing: "Gratuito, suporte opcional" },
    { capability: "Onde os dados ficam", coveo: "Na nuvem do Coveo", lucidworks: "No seu perímetro", turing: "Na sua infraestrutura" },
    { capability: "Mecanismo de busca", coveo: "Índice proprietário", lucidworks: "Baseado no Apache Solr", turing: "Solr, Elasticsearch ou Lucene" },
  ],
  COMPARE_VENDORS: [
    {
      name: "vs Algolia",
      tagline: "Um SaaS de busca totalmente hospedado, com ótima experiência de desenvolvimento e relevância imediata.",
      shines:
        "O Algolia é difícil de bater em busca por palavra-chave puramente hospedada e de pouca operação, com os widgets InstantSearch entre os melhores do mercado, se mandar o seu índice para a nuvem de um fornecedor e pagar por registro e por busca forem aceitáveis.",
      turingFit:
        "Troque quando residência de dados, custo por registro em escala ou ter RAG, chat com fontes e agentes na mesma plataforma importarem. O Viglet Turing roda busca facetada e tolerante a erros, mais IA, na sua própria infraestrutura, sob Apache 2.0.",
    },
    {
      name: "vs Coveo",
      tagline: "Um SaaS corporativo de busca com IA para comércio, atendimento e intranet.",
      shines:
        "O Coveo é forte quando uma grande organização quer relevância gerenciada: ranqueamento por machine learning ajustado no próprio tráfego, respostas generativas com citações e uma longa lista de conectores prontos para Salesforce, ServiceNow, SharePoint e as grandes plataformas de comércio. É vendido e suportado como assinatura corporativa.",
      turingFit:
        "Troque quando o conteúdo precisar ficar na sua própria infraestrutura, quando você quiser escolher o LLM e o mecanismo de busca, ou quando um contrato corporativo for desproporcional ao projeto. O Viglet Turing entrega RAG com fontes, agentes e busca facetada, instalado por você, sob Apache 2.0.",
    },
    {
      name: "vs Lucidworks Fusion",
      tagline: "Uma plataforma corporativa de busca licenciada, baseada em Solr, que você pode instalar.",
      shines:
        "O Fusion é construído sobre o Apache Solr e oferece pipelines poderosos de indexação e consulta com módulos de ML. Pode rodar dentro do seu próprio perímetro, o que resolve a residência de dados, e serve a um time dedicado de busca com orçamento para uma plataforma licenciada.",
      turingFit:
        "Troque quando quiser a mesma instalação própria sem licença: o Viglet Turing está sob Apache 2.0, roda no Solr, no Elasticsearch ou no Lucene, e traz busca facetada, busca semântica, RAG com fontes e agentes juntos, em vez de uma camada de IA à parte.",
    },
    {
      name: "vs Elasticsearch",
      tagline: "O mecanismo de busca que se instala por padrão: poderoso e de baixo nível.",
      shines:
        "O Elasticsearch (e o OpenSearch) é um mecanismo maduro, com agregações profundas, kNN e ferramentas de cluster. Se você tem o time para operá-lo e construir a camada de aplicação, ele vai longe.",
      turingFit:
        "O Viglet Turing roda sobre o Elasticsearch, um dos seus três mecanismos suportados, e acrescenta a camada de aplicação que você teria de construir: esquema como código, RRF híbrido, RAG, chat com fontes, agentes, conectores e um SDK.",
    },
    {
      name: "vs RAG feito em casa (LangChain + banco vetorial)",
      tagline: "Monte a stack você mesmo a partir das peças de um framework.",
      shines:
        "Uma stack montada à mão com LangChain/LlamaIndex dá controle total e nenhuma opinião de produto. Serve a um pipeline de pesquisa sob medida, ou a um time que quer ser dono de cada camada.",
      turingFit:
        "O Viglet Turing é a alternativa que já vem completa: recuperação, reranqueamento, citações, agentes, ferramentas, skills, MCP, streaming, analytics e interface de administração já estão conectados e testados. Você mantém a liberdade de escolha (o provedor de LLM e o mecanismo de busca que quiser) sem manter o encanamento.",
    },
  ],
  FAQ: [
    {
      q: "O Viglet Turing é mesmo gratuito e open source?",
      a: "Sim. A plataforma é open source sob a licença Apache 2.0: o backend, o frontend e os SDKs. Não há cobrança por registro nem por busca. Você roda na sua própria infraestrutura e paga só por ela e pelo provedor de LLM que escolher.",
    },
    {
      q: "O meu conteúdo ou as consultas dos meus usuários saem da minha rede?",
      a: "Não. O Viglet Turing é instalado por você: documentos, embeddings e logs de consulta ficam na sua própria infraestrutura. O que sai é só o que você enviar explicitamente a um provedor de LLM externo, e você pode rodar modelos totalmente locais (Ollama) para manter até isso dentro de casa.",
    },
    {
      q: "Preciso trocar o meu mecanismo de busca?",
      a: "Não. O Viglet Turing roda no Apache Solr, no Elasticsearch ou num índice Lucene embutido, atrás de uma única API de consulta. Se você já opera Elasticsearch ou Solr, o Viglet Turing fica por cima e acrescenta a camada de IA e de aplicação.",
    },
    {
      q: "Fico preso a um fornecedor de LLM?",
      a: "Não. Os provedores suportados (OpenAI, Anthropic, Google Gemini, Mistral, Cohere, AWS Bedrock, Google Vertex AI, Ollama local e endpoints compatíveis com a OpenAI) se conectam atrás de uma única interface, trocáveis por agente. As chaves de API ficam guardadas criptografadas, e reranqueamento e embeddings também são plugáveis.",
    },
    {
      q: "Isso não é só LangChain com uma interface?",
      a: "Não. O Viglet Turing é um produto implantável, não um framework para montar. Recuperação, ranqueamento híbrido, reranqueamento, citações, checagem de fundamentação, agentes, ferramentas, skills, MCP, streaming, conectores, analytics e uma interface de administração já estão construídos, testados e conectados. Você tem a liberdade de uma stack feita em casa sem a manutenção dela.",
    },
    {
      q: "O que é preciso para ter o primeiro resultado?",
      a: "A CLI cria um projeto e sobe um ambiente local com um comando, você provisiona os campos a partir de um manifesto (ou deriva um de documentos de exemplo), indexa os registros em lote e consulta pela API REST ou pelo SDK.",
    },
    {
      q: "Posso confiar nas respostas da IA?",
      a: "As respostas são fundamentadas no seu conteúdo e chegam com citações no texto que você confere até o trecho de origem. Um filtro de relevância configurável descarta correspondências fracas, uma checagem opcional de fundamentação sinaliza respostas sem apoio, e quando nada passa o chat responde de forma determinística que o assunto não é tratado ali, em vez de inventar.",
    },
    {
      q: "Está pronto para produção e é observável?",
      a: "Sim. Métricas Micrometer, analytics de chat e conversão, medidores de acerto de cache e percentis de latência por ferramenta vêm de fábrica, o multi-tenant está disponível atrás de uma feature flag, e suítes de avaliação em YAML deixam você barrar no CI mudanças de agentes e prompts.",
    },
  ],
  AEM_PAGE: {
    eyebrow: "Viglet Turing para Adobe Experience Manager",
    title: "Busca no AEM com IA: um mecanismo e um componente de busca para o AEM",
    description:
      "O argumento das soluções nativas do AEM é ser “nativo do Cloud Service”. Esse também é o limite delas. O Viglet Turing dá ao AEM as mesmas respostas de IA com fontes, em streaming, e mais: busca além do AEM, acrescenta agentes, ferramentas, skills e MCP, roda no provedor de LLM que você escolher e no Solr, no Elasticsearch ou no Lucene embutido, e mantém cada página e cada consulta na sua própria infraestrutura. Open source, Apache 2.0.",
    tryCta: "Experimente ao vivo",
    getStartedCta: "Primeiros passos (em inglês)",
    compareCta: "Compare as alternativas",
    connectorCta: "Documentação do conector AEM (em inglês)",
    demoEyebrow: "Ao vivo, sobre conteúdo real do AEM",
    demoTitle: "Busque e pergunte no site WKND da Adobe",
    demoLead:
      "Este é o WKND, o site de referência da Adobe, com páginas e assets indexados ao vivo pelo conector AEM do Viglet Dumont. Busque com facetas e tolerância a erros, ou faça uma pergunta e receba uma resposta fundamentada e com fontes. Cada resultado e cada citação levam ao site público do WKND, que está em inglês. Mesmo SDK, mesmo acervo, duas visões.",
    howEyebrow: "Como se encaixa",
    howTitle: "Fica ao lado do AEM, sem trocar de plataforma",
    howLead:
      "O AEM continua sendo a fonte de verdade do seu conteúdo. O Viglet Turing se conecta, indexa no mecanismo que você escolher e coloca uma interface de respostas com fontes onde os seus usuários estão.",
    matrixTitle: "Tudo o que uma busca com IA para AEM faz, e o que ela não alcança",
    matrixLead:
      "O Viglet Turing empata com um complemento nativo do Cloud Service no essencial das respostas de IA. A diferença de profundidade aparece em tudo ao redor.",
    matrixNote:
      "Comparação geral, de 2026; confira os recursos atuais de cada fornecedor. “Complemento de IA nativo do AEM” = um produto de busca com IA nativo do Cloud Service; “busca nativa da Adobe” = Query Builder / Omnisearch de fábrica.",
    depthTitle: "Temos mais profundidade",
    depthLead: "Onde um complemento só para AEM chega ao teto, o Viglet Turing continua.",
    faqTitle: "Times de AEM nos perguntam",
    faqLead: "As objeções que vale levantar antes de acrescentar busca com IA ao AEM, com respostas diretas.",
    ctaTitle: "Busca com IA para o AEM na sua própria infraestrutura",
    ctaBody:
      "Instale sob Apache 2.0, conecte o seu AEM numa sessão, traga o seu LLM e o seu mecanismo de busca, e mantenha cada página e cada consulta na sua infraestrutura.",
  },
  AEM_COLUMNS: { ...en.AEM_COLUMNS, aemAi: "Complemento de IA nativo do AEM", adobe: "Busca nativa da Adobe" },
  AEM_MATRIX: words(
    en.AEM_MATRIX,
    [
      "Respostas geradas por IA com citações",
      "Busca vetorial / semântica",
      "Streaming em tempo real por SSE",
      "Busca facetada e tolerante a erros",
      "Indexa AEM 6.5 + AEM as a Cloud Service",
      "Extração de texto de PDFs e assets do DAM",
      "Busca além do AEM (CMS, bancos de dados, arquivos)",
      "Agentes de IA, ferramentas e skills",
      "Servidor e cliente MCP",
      "Ferramentas nativas dos provedores (busca na web, código, uso do computador)",
      "Provedores de LLM",
      "Traga o seu próprio mecanismo de busca",
      "Reranqueamento plugável (LLM / cross-encoder / Cohere)",
      "Checagem de fundamentação e recusa honesta",
      "Open source (Apache 2.0)",
      "Onde ficam o conteúdo e as consultas",
      "Modelo de preço",
    ].map((capability) => ({ capability }))
  ).map((row) => {
    // "yes" and "no" are drawn as icons; the other values are words to translate.
    const pt: Record<string, string> = {
      partial: "parcial",
      connector: "conector",
      native: "nativo",
      none: "nenhum",
      "no (Oak)": "não (Oak)",
      "your infra": "sua infraestrutura",
      "Adobe cloud": "nuvem da Adobe",
      "free / self-host": "gratuito / nos seus servidores",
      "license + consulting": "licença + consultoria",
      "bundled w/ AEM": "incluída no AEM",
    };
    const t = (v: string) => pt[v] ?? v;
    return { ...row, turing: t(row.turing), aemAi: t(row.aemAi), adobe: t(row.adobe) };
  }),
  AEM_STEPS: words(en.AEM_STEPS, [
    {
      title: "Conecte o seu AEM",
      body: "Aponte o conector AEM do Viglet Turing para a sua instância de autoria ou de publicação. Ele percorre páginas, componentes e assets do DAM para um site de Navegação Semântica, extraindo o texto de PDFs e arquivos do Office. Funciona com AEM 6.5+ e AEM as a Cloud Service, sem mudar os seus templates.",
    },
    {
      title: "Indexe no mecanismo que você escolher",
      body: "O conteúdo vai para o Apache Solr, o Elasticsearch ou um índice Lucene embutido com embeddings vetoriais, fora do repositório Oak do AEM. Os campos são descritos como código num manifesto versionado, e o RRF híbrido funde a relevância por palavra-chave e a semântica em cada consulta.",
    },
    {
      title: "Coloque a interface onde quiser",
      body: "Monte a busca com IA e o chat com fontes num componente de página do AEM, num bloco do Adobe Edge Delivery Services (EDS) ou na sua própria SPA, com o SDK em JavaScript puro, sem dependências, ou com o React SDK. As respostas chegam token a token por SSE, com citações que levam à página de origem.",
    },
    {
      title: "Transforme a busca num agente",
      body: "Vá além das respostas: configure um agente que chama as suas ferramentas, preenche slots de formulário, executa skills no padrão da Anthropic num sandbox Docker, se federa por MCP e usa as ferramentas nativas de cada LLM.",
    },
  ]),
  AEM_DEPTH: words(en.AEM_DEPTH, [
    {
      title: "Um índice para todos os repositórios",
      body: "O AEM raramente é a sua única fonte. O Viglet Turing reúne páginas e assets do AEM com WordPress, bancos de dados, compartilhamentos de arquivos e fontes REST num único índice, para que uma resposta cite junto um PDF de política, um registro de produto e uma página do AEM. Uma ferramenta nativa do AEM para na fronteira do AEM.",
    },
    {
      title: "Agentes, não só respostas",
      body: "Além do RAG, configure agentes que chamam as suas ferramentas, preenchem slots de formulário, executam skills num sandbox e passam a conversa para um humano. Uma caixa de busca do AEM vira um assistente que agenda, consulta ou encaminha, não só resume uma página.",
    },
    {
      title: "O LLM e o mecanismo que você escolher",
      body: "OpenAI, Anthropic, Gemini, Mistral, Bedrock, Vertex AI e Ollama local, rodando no Solr, no Elasticsearch ou no Lucene. Troque por agente, guarde as chaves criptografadas e não amarre nada à nuvem de um único fornecedor.",
    },
    {
      title: "Seu conteúdo fica na sua infraestrutura",
      body: "Um complemento nativo do Cloud Service roda, e raciocina sobre o seu conteúdo, dentro da nuvem da Adobe. O Viglet Turing é instalado por você, sob Apache 2.0: páginas, embeddings e logs de consulta ficam guardados na sua própria infraestrutura; os prompts chegam só ao provedor de modelo que você configurar, e um modelo totalmente local mantém até o LLM dentro de casa.",
    },
    {
      title: "MCP + ferramentas nativas dos provedores",
      body: "Exponha a busca do AEM como servidor MCP para clientes de IA, federe com outros servidores MCP e ligue a busca na web, a execução de código e o uso do computador de cada provedor. Cada um é ligado agente por agente e aparece na mesma interface de respostas com fontes.",
    },
    {
      title: "Respostas em que uma marca governada pode confiar",
      body: "Um reranqueamento plugável, um filtro de relevância configurável, uma checagem opcional de fundamentação e uma recusa determinística quando o site não tem a resposta impedem que um site AEM regulado publique alucinações confiantes.",
    },
    {
      title: "Meça no GA4 / GTM, sem configuração no EDS",
      body: "A busca e o chat com fontes emitem um evento de analytics neutro para cada etapa do funil: consulta, clique num resultado, chat, conversão, abandono. O destino para GA4 / Google Tag Manager detecta o gtag / dataLayer que as suas páginas AEM ou blocos do Edge Delivery Services já carregam, e o funil aparece no analytics que o seu time de marketing já usa. Segment, Matomo e Plausible são cobertos por uma saída genérica, e nada é enviado a um fornecedor.",
    },
  ]),
  AEM_CODE: { ...en.AEM_CODE, caption: "Busca com IA e fontes numa página do AEM ou num bloco do EDS" },
  AEM_FAQ: [
    {
      q: "O que é a busca do AEM?",
      a: "A busca do AEM é como visitantes e funcionários encontram o conteúdo gerenciado no Adobe Experience Manager: páginas, componentes e assets do DAM. O Query Builder / Omnisearch de fábrica da Adobe cobre buscas básicas por palavra-chave. Para busca tolerante a erros, facetada e com IA (resultados semânticos e respostas com fontes), você acrescenta uma camada de busca dedicada. O Viglet Turing indexa o seu conteúdo do AEM e entrega essa camada, sem sair do AEM.",
    },
    {
      q: "Como ativo a busca com IA no AEM?",
      a: "Aponte o conector AEM do Viglet Turing para a sua instância de autoria ou de publicação. Ele percorre páginas e assets do DAM (PDFs incluídos) para um índice no Solr, no Elasticsearch ou no Lucene embutido. Depois coloque a busca e o chat com fontes num componente do AEM, num bloco do Edge Delivery Services (EDS) ou na sua SPA, com o SDK em JavaScript sem dependências. Funciona com AEM 6.5 e AEM as a Cloud Service, sem mudar os templates.",
    },
    {
      q: "Existe um componente de busca para AEM que eu possa colocar numa página?",
      a: "Sim. A caixa de busca, as facetas, o autocompletar e o chat de IA com fontes entram num componente de página do AEM ou num bloco do Edge Delivery Services com o SDK em JavaScript sem dependências, ou numa SPA em React com o React SDK. O componente usa o Viglet Turing como mecanismo de busca do AEM, então resultados, ranqueamento e respostas vêm do seu próprio índice, e não do Query Builder da Adobe.",
    },
    {
      q: "Preciso sair do AEM?",
      a: "Não. O Viglet Turing fica ao lado do AEM. O conector indexa AEM 6.5+ e AEM as a Cloud Service (páginas, componentes e assets do DAM) sem mexer nos templates nem no fluxo de autoria. O AEM continua sendo a fonte de verdade do conteúdo; o Viglet Turing acrescenta a camada de busca com IA e de agentes.",
    },
    {
      q: "Ele não fica limitado ao conteúdo do AEM, como as ferramentas nativas?",
      a: "Não. Um complemento nativo do AEM para no repositório do AEM. O Viglet Turing reúne o AEM com WordPress, bancos de dados, compartilhamentos de arquivos e fontes REST num índice, para que uma única resposta com fontes cubra todo o seu acervo, não só o que está no Oak.",
    },
    {
      q: "Para onde vão o meu conteúdo e as consultas dos meus usuários?",
      a: "Para a sua própria infraestrutura. O Viglet Turing é instalado por você, sob Apache 2.0: o conteúdo indexado do AEM, os embeddings e os logs de consulta ficam no seu hardware. Um complemento nativo do Cloud Service raciocina sobre o seu conteúdo dentro da nuvem da Adobe; o Viglet Turing não. Rode modelos locais no Ollama e até o LLM fica dentro de casa.",
    },
    {
      q: "Quais LLMs ele usa? Só OpenAI e Anthropic?",
      a: "Mais que isso. OpenAI, Anthropic Claude, Google Gemini, Mistral, Cohere, AWS Bedrock, Google Vertex AI, Ollama local e endpoints compatíveis com a OpenAI se conectam atrás de uma única interface, trocáveis por agente, com chaves criptografadas. Reranqueamento e embeddings também são plugáveis.",
    },
    {
      q: "Preciso de uma consultoria de várias semanas para instalar?",
      a: "Não. É open source, com uma CLI sem dependências: crie um projeto, suba um ambiente local e aponte o conector para o AEM numa sessão. Não é preciso um projeto pago de implantação.",
    },
    {
      q: "Dá para colocar nas páginas do AEM ou no Edge Delivery Services?",
      a: "Sim. O SDK em JavaScript puro não tem dependências e não depende de framework. Ele roda num componente do AEM, numa tag <script> comum ou num bloco do Adobe EDS (há blocos de exemplo no repositório). Há também um React SDK com hooks e componentes headless para busca, facetas, autocompletar e chat com fontes.",
    },
    {
      q: "Ele lida com PDFs e assets do DAM?",
      a: "Sim. O conector extrai o texto de PDFs e documentos do Office no DAM e os indexa junto com as páginas, para que as respostas citem um asset do mesmo jeito que citam uma página.",
    },
  ],
  PERSONA_PAGE: {
    eyebrow: "Personas · a voz da marca para a IA",
    title: "Seu cliente não quer falar com um LLM. Ele quer falar com a sua empresa.",
    description:
      "Uma voz de IA genérica é indistinguível da das próximas dez empresas que fizeram a mesma pergunta ao mesmo modelo, e cita preços que você nunca aprovou. Uma Persona é o perfil de voz da sua IA: defina uma vez no Viglet Turing, associe a qualquer agente, e cada resposta soa como a sua empresa. Troque o LLM ou as ferramentas e a voz continua. Open source, Apache 2.0.",
    tryCta: "Experimente ao vivo",
    bookCta: "Leia o Persona Book (em inglês)",
    getStartedCta: "Primeiros passos (em inglês)",
    matchEyebrow: "Ao vivo · uma persona como público",
    matchTitle: "Este conteúdo combina com quem vai lê-lo?",
    matchLead:
      "Uma persona também pode ser um leitor com quem você mede o conteúdo. Escolha um público, cole um texto e receba um veredito: uma nota de legibilidade mais uma revisão de IA ancorada no texto, que aponta os trechos exatos que não funcionam, cada um com uma sugestão de reescrita. Isto roda ao vivo contra o backend de demonstração.",
    voicesTitle: "Um modelo, três vozes",
    voicesQuestion: "A mesma pergunta: “vale a pena o plano anual?”",
    voicesLead:
      "A mesma IA, o mesmo modelo, a mesma pergunta. Só a persona muda, e com ela a forma como a sua empresa soa.",
    howEyebrow: "Como funciona",
    howTitle: "Defina uma vez, governe em todo lugar",
    howLead: "A persona é separada do modelo e das ferramentas, então ela é o único lugar onde mora a voz da sua marca.",
    surfacesTitle: "Mais que um prompt de sistema",
    surfacesLead: "Uma Persona é algo que você opera diretamente: uma voz, um público e um participante de pesquisa, tudo reutilizável.",
    matrixTitle: "Por que não escrever só um bom prompt?",
    matrixLead:
      "Dá para ir até certo ponto com engenharia de prompts. Reuso, garantia e medição são onde uma Persona governada fica à frente.",
    matrixNote:
      "“Engenharia de prompts” = prompts de sistema escritos à mão e mantidos agente por agente; “chatbot pronto” = um assistente hospedado com um único prompt de sistema. Visão geral, de 2026.",
    faqTitle: "Times nos perguntam",
    faqLead: "As perguntas que vale levantar antes de dar à sua IA a voz da marca, com respostas diretas.",
    ctaTitle: "Dê a todos os agentes uma só voz: a sua",
    ctaBody:
      "Instale sob Apache 2.0, defina uma persona no admin e associe-a a qualquer Agente de IA. O passo a passo completo, com um exemplo para cada recurso, está no Persona Book.",
  },
  PERSONA_COLUMNS: { turing: "Persona do Viglet Turing", prompt: "Engenharia de prompts", chatbot: "Chatbot pronto" },
  PERSONA_MATRIX: words(
    en.PERSONA_MATRIX,
    [
      "Uma voz da marca, reutilizada em todos os agentes",
      "Vocabulário obrigatório e proibido, garantido",
      "Mascaramento de tom depois da resposta (PT · EN · ES)",
      "Ensinar a voz por exemplos (acervo few-shot)",
      "Fatos da marca ao vivo por MCP, sem reimplantar",
      "Respostas fundamentadas no seu conteúdo indexado",
      "Controle de personalidade Big Five (OCEAN)",
      "Troque o LLM, mantenha a voz",
      "Personas de público + avaliação de adequação do conteúdo",
      "Persona Match: N×N conteúdo × público",
      "Pesquisa sintética com usuários em escala",
      "Rascunhar uma persona a partir de uma gravação de voz",
      "Configurado por quem não é engenheiro, sem código",
    ].map((capability) => ({ capability }))
  ).map((row) => {
    // "yes" and "no" are drawn as icons; the other values are words to translate.
    const pt: Record<string, string> = {
      partial: "parcial",
      "copy-paste": "copiar e colar",
      "two layers": "duas camadas",
      manual: "manual",
      rewrite: "reescrever",
    };
    const t = (v: string) => pt[v] ?? v;
    return { ...row, turing: t(row.turing), prompt: t(row.prompt), chatbot: t(row.chatbot) };
  }),
  PERSONA_STEPS: words(en.PERSONA_STEPS, [
    {
      title: "Defina a voz uma vez",
      body: "Em Administração → Personas, descreva quem é a persona (uma instrução de sistema em texto livre), ajuste o tom, a extensão e o estilo de linguagem, e fixe o vocabulário que você exige e o que você proíbe. Um assistente de autoria com IA rascunha cada campo a partir de um briefing em linguagem simples, e nada é salvo até você aprovar.",
    },
    {
      title: "Associe a qualquer agente",
      body: "Dê a um Agente de IA um catálogo de personas e marque uma como padrão. A voz é separada do cérebro (o LLM) e das mãos (as ferramentas): troque qualquer um, e a persona mantém cada agente associado soando como o mesmo representante da marca. Um fluxo pode até trocar de persona no meio da conversa.",
    },
    {
      title: "Governe em duas camadas",
      body: "Os termos proibidos são barrados duas vezes: no prompt, para que o modelo não pretenda dizê-los, e de novo depois da resposta, onde qualquer escorregão é mascarado como [***] antes de chegar ao usuário. Entende português, inglês e espanhol, e reconhece variações das palavras e frases inteiras. Os auditores de conformidade revisam uma lista, não cada resposta.",
    },
    {
      title: "Meça o público",
      body: "Uma persona também pode ser um perfil de leitor. Avalie se um documento combina com quem deve lê-lo: legibilidade mais uma revisão de IA ancorada no texto. O Persona Match roda isso para muitos conteúdos × muitos públicos numa agenda; a Pesquisa Sintética com Usuários entrevista um grupo antes de você gastar o tempo de um participante real.",
    },
  ]),
  PERSONA_SURFACES: words(en.PERSONA_SURFACES, [
    {
      title: "Uma voz para cada agente",
      body: "Associe uma persona e o agente fala no seu tom, usa as palavras pelas quais você quer ser lembrado e evita as que trazem problema. Converse com uma persona direto numa URL compartilhável para aprovar a voz antes de ir ao ar, sem precisar de um agente.",
    },
    {
      title: "Públicos e adequação do conteúdo",
      body: "Modele um leitor-alvo (nível de leitura, conhecimento do assunto, teto de vocabulário) e meça se uma página combina com ele. Você recebe uma nota de legibilidade (sem IA) mais uma revisão de IA ancorada no texto, que aponta os trechos exatos que não funcionam, cada um com uma sugestão de reescrita.",
    },
    {
      title: "Persona Match (N×N)",
      body: "Um projeto reutilizável que avalia muitos conteúdos contra muitos públicos de uma vez, preenchendo ao vivo um mapa de calor colorido. Ele roda de novo numa agenda diária ou semanal e relê só o que mudou. Exporta para PDF.",
    },
    {
      title: "Persona Dialogue",
      body: "Coloque duas ou mais vozes da marca numa sala e deixe que debatam um tema, turno a turno, ao vivo. Você ouve onde as vozes divergem (um \"diff de vozes\") antes de decidir qual associar a qual agente. Salvo como projetos reutilizáveis.",
    },
    {
      title: "Pesquisa sintética com usuários",
      body: "Entreviste um grupo de personas com um roteiro de pesquisa e resuma os achados por tema, com citações literais e um sinal de saturação \"bom o suficiente\" que avisa quando mais entrevistas deixam de acrescentar. Uma ajuda de descoberta, nunca um substituto para usuários reais.",
    },
    {
      title: "Rascunho a partir de uma gravação",
      body: "Entregue ao Viglet Turing cinco minutos de \"é assim que soa o nosso representante ideal\" e ele transcreve, classifica os campos de estilo e escreve uma instrução de sistema. Você recebe um rascunho de persona para revisar e salvar. Ele sugere, nunca aplica sozinho.",
    },
  ]),
  PERSONA_VOICES: words(en.PERSONA_VOICES, [
    {
      style: "O fechador",
      answer:
        "\"Vale: você trava o preço deste ano e ganha dois meses grátis. A maioria dos times que muda recupera o custo em 90 dias. Quer que eu faça a conta para o seu volume?\"",
      use: "Chat de vendas num site corporativo",
    },
    {
      style: "O consultor",
      answer:
        "Um parágrafo curto que percorre a conta da economia mês a mês, com os limites de cada plano em tópicos, para o leitor conferir por conta própria.",
      use: "Relações com desenvolvedores ou pré-vendas",
    },
    {
      style: "O amigo",
      answer: "\"Bem mais barato no anual 😊 sai 16% a menos. Bora?\"",
      use: "Chat dentro do app de um produto mobile",
    },
  ]),
  PERSONA_FAQ: [
    {
      q: "O que é uma persona de IA?",
      a: "Uma persona é o perfil de voz da sua IA: um pequeno conjunto reutilizável de decisões (instrução de sistema, tom, extensão, vocabulário obrigatório e proibido, personalidade e base de conhecimento opcionais) que troca a voz genérica de um LLM pela da sua empresa. Você a configura uma vez no Viglet Turing e associa a qualquer Agente de IA, e a mesma persona mantém cada agente soando como o mesmo representante da marca.",
    },
    {
      q: "Qual a diferença entre uma persona e um prompt de sistema?",
      a: "Um prompt de sistema é um texto que você escreve à mão dentro de um agente. Uma persona é um objeto governado e reutilizável: é aplicada em duas camadas (os termos proibidos são retirados no prompt e depois da resposta), ensina a voz por exemplos a partir de um acervo few-shot, puxa fatos da marca ao vivo de um servidor MCP e é separada do modelo, então você troca o LLM e mantém a voz. Também é editável por quem não é engenheiro, e a mesma persona é reusada em todos os agentes, em vez de copiada e colada.",
    },
    {
      q: "Uma persona impede a IA de dizer a coisa errada?",
      a: "Sim. É para isso que servem os termos proibidos. Eles são aplicados duas vezes: no prompt, para que o modelo não pretenda dizê-los, e de novo depois da resposta, onde qualquer ocorrência é mascarada como [***] antes de o usuário ver. Funciona em português, inglês e espanhol e reconhece variações e frases inteiras, então 'promoção', 'promoções' e 'promover' são todas pegas. A conformidade revisa uma lista em vez de cada resposta.",
    },
    {
      q: "Preciso reescrever prompts quando troco de LLM?",
      a: "Não. A persona é a voz; o LLM é o cérebro e as ferramentas são as mãos. Como os três são separados, você troca de um provedor para outro (OpenAI, Anthropic, Gemini, Bedrock, Ollama local) e a persona mantém cada agente associado falando do mesmo jeito.",
    },
    {
      q: "Como mantenho preços e promoções atualizados sem engenharia?",
      a: "Aponte a persona para um servidor MCP de Contexto da Marca que você controla. Em cada conversa o Viglet Turing o chama e injeta os fatos atuais num bloco de 'fatos da marca', então o marketing atualiza uma promoção no próprio painel e a próxima mensagem já a reflete, sem editar prompt nem reimplantar. O mesmo MCP alimenta todas as personas de uma vez.",
    },
    {
      q: "Uma persona me diz se o meu conteúdo combina com o público dela?",
      a: "Sim. Modele um leitor-alvo como persona de PÚBLICO (nível de leitura, conhecimento do assunto, teto de vocabulário) e avalie qualquer documento contra ela. Você recebe uma nota de legibilidade fixa mais uma revisão de IA ancorada no texto, que lista o que funciona e o que não, com o trecho exato, o motivo e uma sugestão de reescrita. O Persona Match leva isso a muitos conteúdos × muitos públicos numa agenda.",
    },
    {
      q: "A pesquisa sintética com usuários substitui conversar com usuários reais?",
      a: "Não, e o Viglet Turing diz isso explicitamente. A pesquisa sintética entrevista um grupo de personas para afiar as suas perguntas, levantar temas prováveis e testar uma ideia antes de você gastar o tempo de um participante real. Um sinal de saturação 'bom o suficiente' avisa quando mais entrevistas deixam de acrescentar, e todo estudo se apresenta como ajuda de descoberta. Valide sempre com usuários reais antes de agir.",
    },
    {
      q: "Preciso escrever código para usar personas?",
      a: "Não. As personas são configuradas inteiramente no admin, e um assistente de autoria com IA rascunha cada campo a partir de um briefing em linguagem simples, então alguém de marketing consegue criar uma. Uma API REST (/api/persona e companhia) existe para quem integra por código, mas a operação do dia a dia não precisa dela.",
    },
  ],
  WORDPRESS_PAGE: {
    eyebrow: "Viglet Turing para WordPress e WooCommerce",
    title: "Uma busca que entende o que o cliente quer, respondida com o seu próprio catálogo",
    description:
      "Um plugin de WordPress que indexa posts, páginas e produtos do WooCommerce no Viglet Turing e coloca no site busca enquanto se digita, filtros, respostas com fontes, um copiloto de compras e relatórios de busca. Open source, Apache 2.0.",
    installCta: "Instale o plugin (documentação em inglês)",
    docsCta: "Leia a documentação do plugin (em inglês)",
    runCta: "Rode o Viglet Turing (em inglês)",
    dumontCta: "Viglet Dumont",
    aemCta: "Busca com IA para AEM",
    chapter: "Capítulo",
    beyondTitle: "Além do WordPress",
    demoCta: "Experimente a loja demo no navegador",
    storyEyebrow: "Uma cliente, uma visita",
    storyTitle: "Os dois primeiros dias dela nas montanhas, em oito passos",
    storyLead:
      "A Tarnfell é uma loja de demonstração de artigos para trilha: todo produto e todo guia são inventados, e todo o resto é o plugin e o Viglet Turing funcionando. Cada imagem é tirada da história gravada, em inglês.",
    installEyebrow: "Na sua própria loja",
    installTitle: "Instale, aponte para o Viglet Turing, reindexe",
    installBody:
      "O plugin indexa posts, páginas, tipos de post personalizados e produtos do WooCommerce, provisiona os campos deles como facetas e mantém o índice em dia conforme o conteúdo muda. As respostas, o copiloto e o assistente usam o modelo de linguagem configurado no Viglet Turing, e ficam ocultos num Viglet Turing que não tenha um.",
    faqTitle: "Times de WordPress nos perguntam",
    beyondBody:
      "Busca em mais de um site? O Viglet Dumont indexa Adobe Experience Manager, bancos de dados, compartilhamentos de arquivos e fontes REST no mesmo Viglet Turing, para que uma resposta cite junto um produto, um PDF de política e uma página.",
  },
  WORDPRESS_VIDEO: {
    play: "Assista ao vídeo:",
    languages: "Idioma do vídeo",
    privacy: "Toca a partir do YouTube (youtube-nocookie.com) depois que você aperta o play.",
  },
  WORDPRESS_STORY: words(en.WORDPRESS_STORY, [
    {
      title: "Chega",
      feature: "Buscas populares",
      body: "Antes de digitar, as buscas da semana que encontraram algo aparecem sob a caixa como chips, e o catálogo se mostra de relance. Uma busca que não encontrou nada nunca vira chip.",
      alt: "A página de busca da loja demo com chips de buscas populares sob a caixa.",
    },
    {
      title: "Diz o que precisa",
      feature: "Uma frase vira filtros",
      body: "“jaqueta leve de chuva até $400” aplica o filtro de preço, devolve Entendido: Preço ≤ 400 e deixa na caixa as palavras que sobraram. Um nome escrito errado ganha a correção.",
      alt: "Resultados de busca para uma frase, com o filtro de preço que ela aplicou mostrado como entendido.",
    },
    {
      title: "Pergunta",
      feature: "Respostas com as fontes",
      body: "O Assistente do site responde com os guias e os produtos da própria loja e lista o que leu. Perguntado sobre o tamanho de mochila para uma noite num refúgio, ele cita o guia de mochilas.",
      alt: "A resposta do Assistente do site a uma pergunta, com o guia que ele cita abaixo.",
    },
    {
      title: "Compara",
      feature: "Lado a lado, com um resumo",
      body: "Comparar, marcado nos resultados, abre os produtos juntos: as linhas que diferem ficam destacadas, e um resumo escrito por IA a partir da tabela fica acima dela, identificado como tal.",
      alt: "Uma jaqueta de chuva, luvas e calças comparadas numa tabela, com um resumo de IA acima.",
    },
    {
      title: "Monta o kit",
      feature: "Um plano vira um kit",
      body: "Ela descreve a viagem, e o copiloto do catálogo separa os produtos por necessidade, cada um com preço e estoque do WooCommerce, junto com os guias que cobrem o plano. Um clique põe o kit no carrinho.",
      alt: "Um kit separado por necessidade para uma viagem de dois dias, cada produto com o seu preço.",
    },
    {
      title: "Confere um item",
      feature: "Relacionados, pelo sentido",
      body: "Na página de um produto, Relacionados mostra os produtos e guias mais parecidos, e o copiloto abaixo do produto responde à pergunta dela com os produtos que cita.",
      alt: "Uma página de produto com produtos e guias relacionados e o copiloto do catálogo.",
    },
    {
      title: "Compra",
      feature: "O checkout do próprio WooCommerce",
      body: "O carrinho e o checkout são os da loja: preços e total vêm do WooCommerce, nunca do modelo. A demo paga com um método offline, então o pedido é feito e nada é cobrado.",
      alt: "O checkout do WooCommerce com o kit no resumo do pedido.",
    },
    {
      title: "Bastidores",
      feature: "O que o dono da loja vê",
      body: "A busca do próprio WordPress não encontra nada para “raincoat”; o Viglet Turing encontra as jaquetas de chuva por um sinônimo. Os relatórios de busca listam o que foi buscado e o que não encontrou nada, e um clique transforma uma falha num sinônimo.",
      alt: "O ajuste de busca no wp-admin com o sinônimo recém-adicionado a partir dos relatórios de busca.",
    },
  ]),
  WORDPRESS_FAQ: [
    {
      q: "O plugin precisa do Viglet Dumont?",
      a: "Não. O plugin fala direto com o Viglet Turing: indexa posts, páginas, tipos de post personalizados e produtos do WooCommerce num site do Viglet Turing e busca nele a partir do WordPress. O Viglet Dumont é a plataforma de conectores para as fontes que não são WordPress, como AEM, bancos de dados e compartilhamentos de arquivos.",
    },
    {
      q: "O que ele indexa?",
      a: "Posts, páginas, tipos de post personalizados e produtos do WooCommerce, com as taxonomias e os campos de produto provisionados como facetas. Ele mantém o índice em dia conforme o conteúdo é publicado, atualizado e excluído.",
    },
    {
      q: "As respostas precisam de um modelo de linguagem?",
      a: "As respostas com fontes, o copiloto de compras e o Assistente do site usam o modelo de linguagem configurado no Viglet Turing, e ficam ocultos num Viglet Turing que não tenha um. Busca enquanto se digita, filtros, produtos relacionados e relatórios de busca funcionam sem ele.",
    },
    {
      q: "O modelo pode mudar um preço?",
      a: "Não. Preços, estoque e o total do carrinho vêm sempre do WooCommerce. O copiloto separa produtos que o catálogo tem; ele nunca escreve um preço.",
    },
    {
      q: "Dá para testar sem instalar nada?",
      a: "Sim. A loja demo abre no WordPress Playground, no seu navegador, com o plugin instalado e apontado para um Viglet Turing que tem o catálogo de demonstração.",
    },
  ],
  // T1385: the playground on /br/ speaks Portuguese, and says the corpus is the English
  // documentation. The offline script also matches the Portuguese suggestions.
  PLAYGROUND: {
    searchTab: "Buscar",
    askTab: "Perguntar",
    validateTab: "Validar",
    srAsk: "Exemplo: pergunte ao assistente “O Viglet Turing pode ser instalado nos meus servidores?”. O Viglet Turing busca na própria documentação, que está em inglês, e responde com uma resposta gerada com recuperação (RAG) que cita as páginas da documentação que usou.",
    srSearch: "A aba Buscar faz uma busca facetada por palavra-chave na mesma documentação, e cada resultado oferece “Perguntar sobre isto” para continuar no chat com fontes. A aba Validar verifica se um texto combina com uma persona de leitor escolhida.",
    askAbout: "Fale sobre:",
    corpus: "Documentação do Viglet Turing (em inglês)",
    live: "ao vivo",
    sample: "amostra",
    exitFullscreen: "Sair da tela cheia",
    expand: "Abrir em tela cheia",
    exitFullscreenEsc: "Sair da tela cheia (Esc)",
    close: "Fechar",
    eyebrow: "Teste ao vivo",
    title: "Busque, pergunte e valide, sobre o mesmo conteúdo",
    description: "As três demonstrações rodam no SDK do próprio Viglet Turing, sem dependências, sobre o mesmo acervo: a documentação do Viglet Turing, que está em inglês. A busca encontra a página; o assistente responde com uma resposta RAG com fontes. Troque a persona para ouvir a mesma resposta por outros olhos, ou valide se o seu próprio texto funciona para um leitor. Experimente o “Perguntar sobre isto” de um resultado.",
  },
  SEARCH_DEMO: {
    all: "Todos",
    clearFilters: "Limpar filtros",
    relatedByAi: "Relacionados pela IA",
    relatedFailed: "Não foi possível carregar os documentos relacionados.",
    related: "Relacionados",
    placeholder: "Busque na documentação, em inglês…  (tente “SSO”, “RAG”, “API”)",
    searchLabel: "Demonstração de busca",
    filters: "Filtros",
    closeRelated: "Fechar os documentos relacionados",
    searching: "Buscando…",
    noResults: "Nenhum resultado. Tente outro termo, em inglês.",
    askAbout: "Perguntar sobre isto",
    builtWith: "Feito com @viglet/turing-sdk",
    result: "Resultado",
  },
  CHAT_DEMO: {
    ...en.CHAT_DEMO,
    greeting: "Olá! Sou o assistente do Viglet Turing. Pergunte o que quiser sobre a plataforma; eu busco a resposta na documentação, que está em inglês.",
    personaHint: "A voz do próprio agente, sem persona.",
    suggestions: [
      "O Viglet Turing pode ser instalado nos meus servidores?",
      "Quais provedores de LLM funcionam?",
      "O que os agentes fazem?",
    ],
    script: [
      {
        match: /self.?host|host|infra|data|servidor|instal|dados/i,
        answer:
          "Sim. O Viglet Turing é open source (Apache 2.0) e roda inteiro na sua infraestrutura. Seu conteúdo e os embeddings ficam guardados na sua própria infraestrutura.\n\n```bash\ndocker compose up -d --wait\n```",
        sources: ["Self-hosting guide", "Security & data residency"],
      },
      {
        match: /llm|model|openai|anthropic|gemini|ollama|provider|provedor/i,
        answer:
          "O Viglet Turing não depende de um provedor: **OpenAI**, **Anthropic Claude**, **Google Gemini**, Mistral, AWS Bedrock, Google Vertex AI e modelos locais no **Ollama** se conectam; escolha um por agente.",
        sources: ["LLM providers"],
      },
      {
        match: /agent|tool|ferrament|mcp|skill/i,
        answer:
          "Os agentes chamam ferramentas, executam skills no padrão da Anthropic num sandbox Docker e acessam servidores MCP (com federação entre fornecedores), tudo configurável por agente.",
        sources: ["AI agents", "MCP server"],
      },
    ],
    fallback: {
      answer:
        "O Viglet Turing reúne busca corporativa, RAG e agentes de IA numa única plataforma instalada nos seus servidores. Pergunte sobre instalação, provedores de LLM ou agentes e ferramentas.",
      sources: ["Platform overview"],
    },
    personaLead: "Ouça a mesma resposta por outros olhos. Escolha uma persona para responder.",
    findingRelated: "Buscando páginas relacionadas…",
    relatedPages: "Páginas relacionadas",
    placeholder: "Pergunte sobre o Viglet Turing…",
    inputLabel: "Pergunte ao assistente",
    send: "Enviar",
  },
  CONTENT_FIT_DEMO: {
    sample: {
      content:
        "Nossa plataforma alavanca sinergias best-in-class para operacionalizar uma malha " +
        "cloud-native disruptiva que destrava valor turnkey e mission-critical em escala.",
      summary: "Cheio de jargão e de afirmações abstratas; este leitor quer fatos concretos e verificáveis.",
      fits: ["Transmite ambição e escala"],
      misfits: [
        { span: "alavanca sinergias best-in-class", reason: "jargon", suggestion: "funciona bem em conjunto" },
        { span: "disruptiva", reason: "jargon", suggestion: "uma abordagem de fato nova" },
        { span: "valor turnkey e mission-critical", reason: "too-complex", suggestion: "resultados importantes, prontos para usar" },
      ],
    },
    noPersonas: "Este site de demonstração não oferece personas para validar.",
    failed: "Não foi possível validar este conteúdo agora. Tente de novo.",
    validateAs: "Validar como",
    contentLabel: "Conteúdo a validar",
    placeholder: "Cole um parágrafo e veja se ele funciona para este leitor…",
    validate: "Validar conteúdo",
    fitsHeading: "O que funciona",
    misfitsHeading: "O que não funciona",
    fallbackNote: "Nota só de legibilidade (veredito de IA ao vivo indisponível).",
    liveHint: "Veja o mesmo conteúdo pelos olhos de uma persona: uma nota de adequação, o que funciona e os trechos exatos que não funcionam.",
    offlineHint: "Veredito de amostra exibido sem conexão. Conecte a demonstração ao vivo para uma avaliação real com IA.",
  },
  COPY_COMMAND: { copy: "Copiar comando" },
  // T1386: the AEM page's WKND playground. The WKND site and its page titles stay English
  // (the page says so); the widget's own words and its offline answers are Portuguese.
  WKND_PLAYGROUND: {
    ...en.WKND_PLAYGROUND,
    searchPlaceholder: "Busque no WKND, em inglês…  (tente “surf”, “ski”, “Bali”, “Yosemite”)",
    greeting: "Olá! Pergunte sobre as aventuras, viagens e matérias do WKND. As respostas se baseiam no conteúdo do WKND, em inglês, que o Viglet Turing indexou do AEM.",
    suggestions: [
      "Onde posso surfar?",
      "Recomende uma aventura de esqui",
      "Sobre o que é o WKND?",
    ],
    script: [
      {
        match: /surf|bali|wave|beach|costa rica|onda|praia/i,
        answer:
          "Experimente o **Bali Surf Camp**: as direitas de Nusa Dua são famosas pelas ondas grandes (melhor para surfistas experientes). Para ondas de água fria, o **Arctic Surfing** vai atrás delas dentro do Círculo Polar Ártico.",
        sources: ["Bali Surf Camp", "Arctic Surfing"],
      },
      {
        match: /ski|esqui|snow|neve|mountain|montanha|winter|inverno|slope|touring/i,
        answer:
          "O **Ski Touring Mont Blanc** é esqui de travessia fora de pista pelo vale de Chamonix, aos pés do pico mais alto da Europa Ocidental.",
        sources: ["Ski Touring Mont Blanc"],
      },
      {
        match: /wine|vinho|napa|food|comida|beer|cerveja|portland/i,
        answer:
          "Para comida e bebida, o **Napa Wine Tasting** faz degustações nas vinícolas da região vinícola da Califórnia, e o **Beervana in Portland** percorre a cena de cervejas artesanais do Oregon.",
        sources: ["Napa Wine Tasting", "Beervana in Portland"],
      },
      {
        match: /wknd|about|sobre|who|quem|brand|marca|company|empresa/i,
        answer:
          "O WKND é um coletivo de entusiastas de atividades ao ar livre, música, artesanato, esportes de aventura e viagens que compartilham suas experiências.",
        sources: ["About WKND"],
      },
    ],
    fallback: {
      answer:
        "O WKND cobre aventuras de surf, esqui, ciclismo, camping e viagens pelo mundo. Pergunte sobre um destino ou uma atividade (surfe, esqui, região de vinhos) ou sobre o que é o WKND.",
      sources: ["WKND Adventures & Travel"],
    },
    askAbout: "Fale sobre:",
    searchTab: "Buscar no WKND",
    askTab: "Perguntar ao WKND",
    provenance: "Conteúdo WKND da Adobe · indexado do AEM pelo conector do Viglet Dumont",
    corpus: "WKND no AEM",
    live: "ao vivo",
    sample: "amostra",
  },
  PLAYGROUND_PERSONAS: words(en.PLAYGROUND_PERSONAS, [
    {
      name: "Desenvolvedor cético",
      description: "Engenheiro sênior. Quer respostas precisas e verificáveis e desconfia de exageros.",
    },
    {
      name: "Comprador corporativo",
      description: "Quem decide a compra, atrás de valor para o negócio, segurança e conformidade.",
    },
    {
      name: "Usuário iniciante",
      description: "Novo no produto. Precisa de explicações simples, sem jargão.",
    },
  ]),
};
