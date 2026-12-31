# Groczy Sign In

The client `groczy_storefront`, with which the storefront signs customers in (authorization code flow with PKCE). It is public: a browser can keep no secret, so there is none. What protects it is the address: SAP Commerce sends customers back only to `/oauth-callback` of your storefront, from [groczystorefront](../groczystorefront/README.md).

**After a change of that address**, install this extension again.

If the storefront passes requests on to SAP Commerce, `/authorizationserver` must keep the storefront's address in the header `Origin`. Otherwise signing in ends with "Login page configuration does not match the request".

## Sign in with Google

It is optional, and comes from the repository [easy-logins](https://github.com/panwar-amit/easy-logins). The storefront has the button already and shows it once Groczy has a client ID:

1. Install `easysociallogin` and `easygooglelogin` from there.
2. Get a client ID as the [guide of easygooglelogin](https://github.com/panwar-amit/easy-logins/blob/main/easygooglelogin/README.md) says. The authorised origins are the address of your storefront. For your own computer they are `http://localhost` and `https://localhost:4200`.
3. Set it in your `local.properties` or the Cloud Portal, and restart. The ending `.groczy` keeps the login away from your other sites:

```properties
easygooglelogin.clientId.groczy=<client ID>
```

Good to know: a new customer from Google gets an account without the code by e-mail, because Google has checked the address, and without a password. "Forgot password" sets one, and needs a mail server. The login page loads a script from Google, so name Google in your privacy notice.

**Uninstall:** nobody can sign in through this storefront. The customers stay.
