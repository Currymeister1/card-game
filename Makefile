COMPOSE := docker compose
PROFILES_ALL := --profile app --profile mcp --profile rag

.PHONY: up up-rag up-mcp up-app down down-rag down-mcp down-app ps logs config

# Start everything (application + mcp + rag stacks)
up:
	$(COMPOSE) $(PROFILES_ALL) up -d --build

# RAG project + Qdrant
up-rag:
	$(COMPOSE) --profile rag up -d --build

# MCP project + Postgres
up-mcp:
	$(COMPOSE) --profile mcp up -d --build

# Application only
up-app:
	$(COMPOSE) --profile app up -d --build

down:
	$(COMPOSE) $(PROFILES_ALL) down

down-rag:
	$(COMPOSE) --profile rag down

down-mcp:
	$(COMPOSE) --profile mcp down

down-app:
	$(COMPOSE) --profile app down

ps:
	$(COMPOSE) $(PROFILES_ALL) ps

logs:
	$(COMPOSE) $(PROFILES_ALL) logs -f

# Validate the composed configuration
config:
	$(COMPOSE) $(PROFILES_ALL) config
