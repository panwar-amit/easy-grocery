import com.github.panwaramit.easy.groczy.publish.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczyPublisher(Publisher)
    groczyPublishRunner(PublishRunner)
    groczyPublishJob(PublishJob) { it.parent = ref('easyJobPerformable') }
}

logger.info "[${extension.id}] beans registered"
