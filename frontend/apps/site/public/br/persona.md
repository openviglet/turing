# Personas de IA: dê à sua IA a voz da marca

> Seu cliente não quer falar com um LLM. Ele quer falar com a sua empresa. Uma Persona é
> o perfil de voz da sua IA no Viglet Turing: defina uma vez, associe a qualquer Agente
> de IA, e cada resposta soa como a sua empresa. Troque o LLM ou as ferramentas e a voz
> continua. Instalado nos seus servidores, open source (Apache 2.0).

Página: https://turing.viglet.org/br/persona/

## O que é uma persona de IA?

Uma persona é o perfil de voz da sua IA: um pequeno conjunto reutilizável de decisões
(instrução de sistema, tom, extensão, vocabulário obrigatório e proibido, personalidade
Big Five e base de conhecimento opcionais) que troca a voz genérica de um LLM pela da sua
empresa. Você a configura uma vez em Administração → Personas e associa a qualquer Agente
de IA; a mesma persona mantém cada agente soando como o mesmo representante. A voz é
separada do modelo e das ferramentas, então você troca o LLM e mantém a persona.

## Como uma persona chega à produção (4 passos)

1. **Defina a voz uma vez.** Descreva quem é a persona (uma instrução de sistema em texto
   livre), ajuste o tom, a extensão e o estilo de linguagem, e fixe o vocabulário que você
   exige e o que proíbe. Um assistente de autoria com IA rascunha cada campo a partir de um
   briefing em linguagem simples; nada é salvo até você aprovar.
2. **Associe a qualquer agente.** Dê a um agente um catálogo de personas e marque uma como
   padrão. Um fluxo de chat pode trocar a persona ativa no meio da conversa.
3. **Governe em duas camadas.** Os termos proibidos são barrados no prompt (o modelo não
   pretende dizê-los) e de novo depois da resposta, onde qualquer escorregão é mascarado
   como `[***]`. Funciona em português, inglês e espanhol e reconhece variações das
   palavras e frases inteiras.
4. **Meça o público.** Transforme uma persona num perfil de leitor e avalie se o conteúdo
   combina com quem deve lê-lo (legibilidade + uma revisão de IA ancorada no texto). O
   Persona Match leva isso a muitos conteúdos × muitos públicos numa agenda.

## Por que não escrever só um bom prompt?

| Recurso | Persona do Viglet Turing | Engenharia de prompts | Chatbot pronto |
| --- | --- | --- | --- |
| Uma voz da marca, reutilizada em todos os agentes | Sim | Copiar e colar | Parcial |
| Vocabulário obrigatório e proibido, garantido | Duas camadas | Não | Não |
| Mascaramento de tom depois da resposta (PT · EN · ES) | Sim | Não | Não |
| Ensinar a voz por exemplos (acervo few-shot) | Sim | Manual | Não |
| Fatos da marca ao vivo por MCP, sem reimplantar | Sim | Não | Não |
| Respostas fundamentadas no seu conteúdo indexado | Sim | Manual | Não |
| Controle de personalidade Big Five (OCEAN) | Sim | Não | Não |
| Troque o LLM, mantenha a voz | Sim | Reescrever | Não |
| Personas de público + avaliação de adequação do conteúdo | Sim | Não | Não |
| Persona Match: N×N conteúdo × público | Sim | Não | Não |
| Pesquisa sintética com usuários em escala | Sim | Não | Não |
| Rascunhar uma persona a partir de uma gravação de voz | Sim | Não | Não |
| Configurado por quem não é engenheiro, sem código | Sim | Não | Parcial |

## Mais que um prompt de sistema

- **Uma voz para cada agente.** Fala no seu tom, usa o seu vocabulário obrigatório e evita
  os termos proibidos. Converse com uma persona direto numa URL compartilhável para aprovar
  a voz antes de ir ao ar.
- **Públicos e adequação do conteúdo.** Modele um leitor-alvo (nível de leitura,
  conhecimento do assunto, teto de vocabulário) e avalie se uma página combina com ele, com
  os trechos exatos que não funcionam e sugestões de reescrita.
- **Persona Match (N×N).** Um projeto reutilizável que avalia muitos conteúdos contra
  muitos públicos de uma vez, numa agenda diária ou semanal, com um mapa de calor ao vivo e
  exportação para PDF.
- **Persona Dialogue.** Coloque duas ou mais vozes da marca numa sala e deixe que debatam
  um tema ao vivo, para ouvir um "diff de vozes" antes de decidir qual associar.
- **Pesquisa sintética com usuários.** Entreviste um grupo de personas com um roteiro de
  pesquisa e resuma por tema, com um sinal de saturação. Uma ajuda de descoberta, nunca um
  substituto para usuários reais.
- **Rascunho a partir de uma gravação.** Transcreva cinco minutos de "é assim que soa o
  nosso representante ideal" num rascunho de persona para revisar e salvar.

## Demonstração ao vivo

Uma demonstração ao vivo de adequação do conteúdo roda em
https://turing.viglet.org/br/persona/: escolha uma persona de público, cole um texto e
receba um veredito (legibilidade + revisão de IA ancorada no texto) contra o backend de
demonstração.

## O Persona Book

O guia completo, com um exemplo para cada recurso e seis cenários de clientes (e-commerce,
bancos, saúde, SaaS, setor público, mídia), é "The Persona Book", em inglês:
https://turing.viglet.org/docs/persona-book/

## Links

- Página de personas: https://turing.viglet.org/br/persona/
- The Persona Book (em inglês): https://turing.viglet.org/docs/persona-book/
- Referência de personas (em inglês): https://turing.viglet.org/docs/personas/
- Documentação (em inglês): https://turing.viglet.org/docs/
