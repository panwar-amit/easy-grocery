# Groczy Sign In

The client `groczy_storefront`, with which the storefront signs customers in (authorization code flow with PKCE). It is public: a browser can keep no secret, so there is none. What protects it is the address: SAP Commerce sends customers back only to `/oauth-callback` of your storefront, from [groczystorefront](../groczystorefront/README.md).

**After a change of that address**, install this extension again.

If the storefront passes requests on to SAP Commerce, `/authorizationserver` must keep the storefront's address in the header `Origin`. Otherwise signing in ends with "Login page configuration does not match the request".

**Uninstall:** nobody can sign in through this storefront. The customers stay.
