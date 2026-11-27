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
};
