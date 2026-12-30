import com.github.panwaramit.easy.groczy.paytm.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczyPaytmClient(PaytmClient)
    // Other extensions use it by this name, for UPI links and QR codes
    groczyPaytm(Paytm)
    groczyPaytmMethod(PaytmMethod)
    addToList('groczyPayMethods.methods', 'groczyPaytmMethod')
}

logger.info "[${extension.id}] beans registered"
