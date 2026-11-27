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
};
