# Groczy Shopping Assistant

Customers write or speak to an assistant in the storefront, in English or Hindi. It finds and compares products, says what belongs into a dish, fills the cart, looks up orders and opens the checkout. **It never orders or pays.**

This extension holds one thing: where the assistant of Groczy is. The rest comes from others:

| Part | What it does |
|---|---|
| [agenticshoppingassistant](https://github.com/panwar-amit/intelligent-easy-extensions/tree/main/agenticshoppingassistant), an easy extension of another repository | The services for the storefront, and the key |
| An agentic commerce server | Talks to the language model. Groczy needs an entry of its own there |
| [@amitpanwar/agentic-shopping-assistant-sap](https://github.com/panwar-amit/spartacus-libraries/tree/main/projects/agentic-shopping-assistant), a library | The window in the storefront |

## Install

1. Install `agenticshoppingassistant` as its guide says, with its key or certificate. If it serves another site already, leave it as it is: one installation serves all sites.
2. Set the address of Groczy on the agentic commerce server, and install this extension:

| Property | What it is |
|---|---|
| `groczyassistant.url` | Exactly the `publicUrl` of the shop there. **Needed, before you install.** On your own computer `http://groczy.localhost:8080` |

3. Add Groczy on the agentic commerce server: base site `groczy`, currency `INR`, language `en`, and `chat` with `languages: [hi]`.

**Try it:** `https://<server>/occ/v2/groczy/easy/shopping-assistant` answers with the assistant's name. "This site has no assistant" means that the server does not know Groczy, or does not answer.

## Good to know

- **It knows no allergens** and not whether something is vegetarian. Tell it so in the `instructions` of the shop on the server, so that it sends customers to the page of the product instead of guessing.
- What customers write goes to the provider of the language model. Name the provider in your privacy notice.
- All sites share the name of the assistant, which the installer of `agenticshoppingassistant` asks for.
- To pause it, set the consumed destination `agentic-shopping-assistant-groczy` to inactive in Backoffice.

**Uninstall:** the assistant leaves this storefront. Other sites keep theirs. If `agenticshoppingassistant` was uninstalled in the meantime, install this extension again after it.
