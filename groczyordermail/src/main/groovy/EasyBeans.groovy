import com.github.panwaramit.easy.groczy.ordermail.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczyOrderMail(OrderMail)

    // SAP's factory makes the data for every e-mail. This one asks it first, and adds something for orders with GST only
    groczyOrderMailContextFactory(OrderMailContextFactory) {
        original = ref('emailContextFactory')
    }
    registerAlias('groczyOrderMailContextFactory', 'emailContextFactory')
}

logger.info "[${extension.id}] beans registered"
