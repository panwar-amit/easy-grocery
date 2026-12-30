import com.github.panwaramit.easy.groczy.googlepay.GooglePayMethod

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczyGooglePayMethod(GooglePayMethod)
    addToList('groczyPayMethods.methods', 'groczyGooglePayMethod')
}

logger.info "[${extension.id}] beans registered"
